package com.allright.serverinventory.warehouse;

import com.allright.serverinventory.global.exception.BusinessException;
import com.allright.serverinventory.warehouse.domain.Warehouse;
import com.allright.serverinventory.warehouse.domain.WarehouseType;
import com.allright.serverinventory.warehouse.dto.request.WarehouseActiveRequest;
import com.allright.serverinventory.warehouse.dto.response.WarehouseResponse;
import com.allright.serverinventory.warehouse.exception.WarehouseErrorCode;
import com.allright.serverinventory.warehouse.repository.WarehouseRepository;
import com.allright.serverinventory.warehouse.service.WarehouseCommandService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 실제 DB가 필요한 통합 테스트 (Jenkins는 Postgres를 주입, 로컬은 SPRING_DATASOURCE_* 지정)
@SpringBootTest
class WarehouseConcurrencyTest {

    static final String HQ_A = "WH-HQ-TA";
    static final String HQ_B = "WH-HQ-TB";

    @Autowired
    WarehouseCommandService service;
    @Autowired
    WarehouseRepository warehouseRepository;
    @Autowired
    PlatformTransactionManager transactionManager;

    List<String> originallyActiveHq;
    ExecutorService executor;
    CountDownLatch releaseA;

    @BeforeEach
    void setUp() {
        executor = Executors.newFixedThreadPool(2);
        releaseA = new CountDownLatch(1);

        // 이전 실행이 남긴 테스트 데이터가 있으면 먼저 지운다
        warehouseRepository.findByCode(HQ_A).ifPresent(warehouseRepository::delete);
        warehouseRepository.findByCode(HQ_B).ifPresent(warehouseRepository::delete);

        // 시드의 HQ를 모두 비활성으로 두고, 활성 HQ가 정확히 2개(A, B)인 상태를 만든다
        List<Warehouse> hqs = warehouseRepository.findAllByOrderByCodeAsc().stream()
                .filter(w -> w.getType() == WarehouseType.HQ)
                .toList();
        originallyActiveHq = hqs.stream().filter(Warehouse::isActive).map(Warehouse::getCode).toList();
        hqs.forEach(w -> {
            w.changeActive(false);
            warehouseRepository.save(w);
        });
        warehouseRepository.save(Warehouse.of(HQ_A, "동시성 테스트 A", WarehouseType.HQ, null, null, true));
        warehouseRepository.save(Warehouse.of(HQ_B, "동시성 테스트 B", WarehouseType.HQ, null, null, true));
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        // 테스트가 중간에 실패해도 대기 중인 트랜잭션을 먼저 끝낸 뒤 원래 상태로 복구한다
        releaseA.countDown();
        executor.shutdown();
        executor.awaitTermination(15, TimeUnit.SECONDS);

        warehouseRepository.findByCode(HQ_A).ifPresent(warehouseRepository::delete);
        warehouseRepository.findByCode(HQ_B).ifPresent(warehouseRepository::delete);
        originallyActiveHq.forEach(code -> warehouseRepository.findByCode(code).ifPresent(w -> {
            w.changeActive(true);
            warehouseRepository.save(w);
        }));
    }

    @Test
    @DisplayName("활성 HQ가 2개일 때 서로 다른 HQ를 동시에 비활성화하면 한쪽만 성공한다")
    void concurrentDeactivation_onlyOneSucceeds() throws Exception {
        CountDownLatch aDeactivated = new CountDownLatch(1);

        // A: 비활성화한 뒤 커밋하지 않고 대기 (잠금을 쥔 상태)
        Future<?> a = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            service.changeActive(HQ_A, new WarehouseActiveRequest(false, 0L));
            aDeactivated.countDown();
            await(releaseA);
        }));
        assertThat(aDeactivated.await(10, TimeUnit.SECONDS)).isTrue();

        // B: A가 커밋하기 전에 다른 HQ를 비활성화 시도
        Future<WarehouseResponse> b = executor.submit(
                () -> service.changeActive(HQ_B, new WarehouseActiveRequest(false, 0L)));

        // 잠금 때문에 B는 A가 끝날 때까지 대기해야 한다 (잠금이 없으면 바로 성공해 버린다)
        assertThatThrownBy(() -> b.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);

        releaseA.countDown();
        a.get(10, TimeUnit.SECONDS);

        // A가 커밋된 뒤 B는 활성 HQ가 1개뿐임을 보고 거부된다
        assertThatThrownBy(() -> b.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(WarehouseErrorCode.LAST_HQ_WAREHOUSE));

        assertThat(warehouseRepository.countByTypeAndActiveTrue(WarehouseType.HQ)).isEqualTo(1);
    }

    private void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
