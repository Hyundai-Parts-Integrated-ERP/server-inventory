package com.allright.serverinventory.stock.seed;

import com.allright.serverinventory.global.util.SeedCsv;
import com.allright.serverinventory.stock.domain.Stock;
import com.allright.serverinventory.stock.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Profile({"local", "dev"})
@Order(2)
@RequiredArgsConstructor
public class StockSeeder implements ApplicationRunner {

    private final StockRepository stockRepository;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // 중복 적재 방지
        if (stockRepository.count() > 0) {
            return ;
        }

        // sku | warehouse_code | current_stock | reserved_stock | safety_stock | location
        List<Stock> stocks = SeedCsv.read("seed/initial_stocks.csv").stream()
                .map(c -> Stock.of(
                        c[0], c[1],
                        Integer.parseInt(c[2]),
                        Integer.parseInt(c[3]),
                        Integer.parseInt(c[4])))
                .toList();
        stockRepository.saveAll(stocks);
    }
}
