package ai.motoria.parts.service;

import ai.motoria.parts.dto.PartsViews;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * CSV of the settlement of a store (add-marketplace-accesorios): one row per movement (order, date in Costa Rica,
 * kind, base, percentage and signed amount in CRC) and the totals: sales, commission, refunds and net to pay. UTF-8 with BOM; text cells never
 * start a formula.
 */
final class PartsSettlementCsv {

    static final String HEADER = "pedido,fecha,movimiento,base_crc,porcentaje,monto_crc";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE
            .withZone(ZoneId.of("America/Costa_Rica"));

    private PartsSettlementCsv() {
    }

    static String write(PartsViews.Settlement settlement) {
        StringBuilder csv = new StringBuilder("\uFEFF").append(HEADER).append('\n');
        for (PartsViews.LedgerLine line : settlement.lines()) {
            csv.append(cell(line.orderCode())).append(',')
                    .append(line.accruedAt() == null ? "" : DATE.format(line.accruedAt())).append(',')
                    .append(line.kind().name()).append(',')
                    .append(number(line.baseAmount())).append(',')
                    .append(number(line.ratePct())).append(',')
                    .append(number(line.amount())).append('\n');
        }
        csv.append("VENTAS,").append(settlement.period()).append(",,,,").append(number(settlement.salesTotal()))
                .append('\n');
        csv.append("COMISION,").append(settlement.period()).append(",,,,")
                .append(number(settlement.commissionTotal().negate())).append('\n');
        csv.append("REEMBOLSOS,").append(settlement.period()).append(",,,,")
                .append(number(settlement.refundsTotal().negate())).append('\n');
        csv.append("NETO,").append(settlement.period()).append(',').append(cell(settlement.storeName())).append(",,,")
                .append(number(settlement.netAmount())).append('\n');
        return csv.toString();
    }

    private static String number(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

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
