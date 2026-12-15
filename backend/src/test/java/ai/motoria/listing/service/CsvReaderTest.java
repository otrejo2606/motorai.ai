package ai.motoria.listing.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CsvReaderTest {

    @Test
    void readsQuotedFieldsAndSemicolons() {
        List<List<String>> rows = CsvReader.read("﻿placa;precio;descripcion\r\nABC123;8.500.000;\"Dice \"\"hola\"\"; y más\"\n\n");
        assertEquals(2, rows.size());
        assertEquals(List.of("ABC123", "8.500.000", "Dice \"hola\"; y más"), rows.get(1));
    }

    @Test
    void rejectsAnUnclosedQuote() {
        assertThrows(IllegalArgumentException.class, () -> CsvReader.read("a,b\n\"x,y"));
    }
}
