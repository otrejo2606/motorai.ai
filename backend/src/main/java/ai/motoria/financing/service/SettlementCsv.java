package ai.motoria.financing.service;

import ai.motoria.financing.dto.RemunerationViews.CommissionLine;
import ai.motoria.financing.dto.RemunerationViews.SettlementView;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * CSV of a settlement (add-estudio-crediticio D13): one row per request with its MOT code, date (Costa Rica), mode,
 * concept, base and amounts in USD, and a total row. Comma separated, dot decimals, UTF-8 with BOM for spreadsheets.
 */
final class SettlementCsv {

    static final String HEADER = "codigo_mot,fecha,modalidad,concepto,vehiculo,monto_base,moneda_base,base_usd,"
            + "tipo_cambio,porcentaje,bruto_usd,anticipo_descontado_usd,monto_usd";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE
            .withZone(ZoneId.of("America/Costa_Rica"));

    private SettlementCsv() {
    }

    static String write(SettlementView settlement) {
        StringBuilder csv = new StringBuilder("\uFEFF").append(HEADER).append('\n');
        for (CommissionLine line : settlement.lines()) {
            csv.append(cell(line.motCode())).append(',')
                    .append(line.accruedAt() == null ? "" : DATE.format(line.accruedAt())).append(',')
                    .append(line.mode()).append(',')
                    .append(line.kind()).append(',')
                    .append(cell(line.vehicleTitle())).append(',')
                    .append(number(line.baseAmount())).append(',')
                    .append(line.baseCurrency() == null ? "" : line.baseCurrency()).append(',')
                    .append(number(line.baseUsd())).append(',')
                    .append(number(line.exchangeRate())).append(',')
                    .append(number(line.ratePct())).append(',')
                    .append(number(line.grossAmount())).append(',')
                    .append(number(line.advanceDeducted())).append(',')
                    .append(number(line.amount())).append('\n');
        }
        csv.append("TOTAL,").append(settlement.period()).append(",,,").append(cell(settlement.bankName()))
                .append(",,,,,,,,").append(number(settlement.totalAmount())).append('\n');
        return csv.toString();
    }

    private static String number(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    /** Quotes a text cell and neutralizes formulas (a cell must never start with = + - @ in a spreadsheet). */
    static String cell(String value) {
        if (value == null) {
            return "";
        }
        String text = value;
        if (!text.isEmpty() && "=+-@".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || !text.equals(value)) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
