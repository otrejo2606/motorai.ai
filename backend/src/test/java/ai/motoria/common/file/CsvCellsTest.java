package ai.motoria.common.file;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Audit B2: exported CSV cells never start a formula nor break the row. */
class CsvCellsTest {

    @Test
    void formulaStartsAreNeutralized() {
        assertEquals("\"'=HYPERLINK(\"\"http://x\"\")\"", CsvCells.cell("=HYPERLINK(\"http://x\")"));
        assertEquals("\"'+1\"", CsvCells.cell("+1"));
        assertEquals("\"'-1\"", CsvCells.cell("-1"));
        assertEquals("\"'@SUM(A1)\"", CsvCells.cell("@SUM(A1)"));
        assertEquals("\"'\t=1+1\"", CsvCells.cell("\t=1+1"));
        assertEquals("\"'\r=1+1\"", CsvCells.cell("\r=1+1"));
    }

    @Test
    void separatorsAndLineBreaksAreQuoted() {
        assertEquals("\"Toyota\rHilux\"", CsvCells.cell("Toyota\rHilux"));
        assertEquals("\"a\tb\"", CsvCells.cell("a\tb"));
        assertEquals("\"a\nb\"", CsvCells.cell("a\nb"));
        assertEquals("\"a,b\"", CsvCells.cell("a,b"));
        assertEquals("\"a;b\"", CsvCells.cell("a;b", ';'));
        assertEquals("\"say \"\"hi\"\"\"", CsvCells.cell("say \"hi\""));
    }

    @Test
    void otherControlCharactersAreRemoved() {
        assertEquals("Toyota", CsvCells.cell("To\u0001yo\u0000ta\u007f\u0085"));
        // A control character cannot hide a formula start either.
        assertEquals("\"'=1\"", CsvCells.cell("\u0001=1"));
    }

    @Test
    void plainTextIsKept() {
        assertEquals("", CsvCells.cell(null));
        assertEquals("", CsvCells.cell(""));
        assertEquals("Banco Ficticio S.A.", CsvCells.cell("Banco Ficticio S.A."));
        assertEquals("MOT-2026-0001", CsvCells.cell("MOT-2026-0001"));
    }
}
