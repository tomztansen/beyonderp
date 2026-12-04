// INCOMING: satu baris per PO Line, dan PO Line pada baris hasil sync (otomatis) tidak boleh diganti.
def poId = (header.po_line_id instanceof Map) ? header.po_line_id.id : header.po_line_id
poId = (poId == null || poId.toString().trim() == "") ? null : new BigDecimal(poId.toString()).longValue()
def selfId = (!isNew && header.id) ? new BigDecimal(header.id.toString()).longValue() : 0L

if (poId != null) {
    def other = db.getValue("SELECT id FROM dynamic.tsincoming WHERE po_line_id = ? AND id <> ? LIMIT 1", poId, selfId)
    if (other != null) {
        showError("Duplicate PO Line", "This PO Line already has an Incoming row (row " + other + ").<br/>Please edit that row instead.")
        return false
    }
}

if (selfId != 0L) {
    def old = db.queryForMap("SELECT po_line_id, is_auto FROM dynamic.tsincoming WHERE id = ?", selfId)
    if (old != null && old.is_auto) {
        def oldPo = old.po_line_id
        def same = (oldPo == null && poId == null) || (oldPo != null && poId != null && oldPo.toString() == poId.toString())
        if (!same) {
            showError("Not allowed", "The PO Line of an auto-generated row cannot be changed.")
            return false
        }
    }
}
return true
