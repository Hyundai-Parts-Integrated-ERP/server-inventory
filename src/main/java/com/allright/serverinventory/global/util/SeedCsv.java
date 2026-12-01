package com.allright.serverinventory.global.util;

import org.springframework.core.io.ClassPathResource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class SeedCsv {

    private SeedCsv() {}

    // 헤더 한 줄을 건너뛰고, 쉼표로 나눈 행 목록을 반환 (빈 칸 유지)
    public static List<String[]> read(String classpath) {
        try (var in = new ClassPathResource(classpath).getInputStream();
             var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return reader.lines()
                    .skip(1)
                    .filter(line -> !line.isBlank())
                    .map(line -> line.split(",", -1))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
