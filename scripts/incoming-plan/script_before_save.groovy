// INCOMING_PLAN: Agreement Line, Plan Date dan Plan Qty wajib; total rencana satu agreement line tidak boleh melebihi Committed Qty-nya.
def lineRaw = (header.agreement_line_id instanceof Map) ? header.agreement_line_id.id : header.agreement_line_id
def lineId = (lineRaw == null || lineRaw.toString().trim() == "") ? null : new BigDecimal(lineRaw.toString()).longValue()
if (lineId == null) {
    showError("Required Field", "<b>Agreement Line</b> is required")
    return false
}
if (!header.plan_date) {
    showError("Required Field", "<b>Plan Date</b> is required")
    return false
}
def qtyStr = header.plan_qty?.toString()
def qty = (qtyStr == null || qtyStr.trim() == "") ? null : new BigDecimal(qtyStr)
if (qty == null || qty <= 0) {
    showError("Validation", "<b>Plan Qty</b> must be greater than 0")
    return false
}
def selfId = (!isNew && header.id) ? new BigDecimal(header.id.toString()).longValue() : 0L
def line = db.queryForMap("SELECT gl.committedqty AS committed, (SELECT coalesce(sum(p.plan_qty), 0) FROM dynamic.incoming_plan p WHERE p.agreement_line_id = gl.id AND p.id <> ?) AS others FROM dynamic.axagreementline gl WHERE gl.id = ?", selfId, lineId)
if (line == null) {
    showError("Validation", "The selected Agreement Line was not found")
    return false
}
def committed = new BigDecimal(line.committed.toString())
def others = new BigDecimal(line.others.toString())
if (others + qty > committed) {
    showError("Plan exceeds Committed Qty",
        "Total plan would be <b>" + (others + qty) + "</b>, but this agreement line is committed for <b>" + committed + "</b>.<br/>" +
        "Already planned in other rows: <b>" + others + "</b>. Maximum for this row: <b>" + (committed - others) + "</b>.")
    return false
}
return true
