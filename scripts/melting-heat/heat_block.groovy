
// =============================================================================
// BAGIAN 1B: Foundry - Melting (mhresource id 26)
//  - Heat ID wajib diisi
//  - Material heat (msspectro.materialcode) harus sama dengan material produk
//    (msitem.abmengineermaterialid) di SETIAP baris detail. 1 baris saja berbeda
//    atau material produk kosong -> simpan ditolak, semua baris bermasalah ditampilkan.
// =============================================================================
if (currentMhResourceId?.toString() == "26") {
    def heatIdVal = (header.heatid instanceof Map) ? header.heatid.id : header.heatid
    if (heatIdVal == null || heatIdVal.toString().trim() == "") {
        showError("Required Field", "<b>Heat ID</b> cannot be empty for Foundry - Melting!")
        return false
    }

    def heatMaterial = (db.getValue("SELECT materialcode FROM dynamic.msspectro WHERE id = ?", heatIdVal) ?: "").toString().trim()
    if (heatMaterial == "") {
        showError("Validation", "The selected <b>Heat ID</b> has no material code, so it cannot be used for Foundry - Melting.")
        return false
    }

    // Satu query untuk semua production order di grid
    def orderIds = []
    for (r in detailRows) {
        def oid = (r.tsproductionorderid instanceof Map) ? r.tsproductionorderid.id : r.tsproductionorderid
        if (oid != null && oid.toString().trim() != "") {
            def oidLong = new BigDecimal(oid.toString()).longValue()
            if (!orderIds.contains(oidLong)) orderIds << oidLong
        }
    }

    def itemByOrder = [:]
    if (!orderIds.isEmpty()) {
        def marks = orderIds.collect { "?" }.join(",")
        def itemRows = db.queryForList(
            "SELECT o.id AS orderid, i.itemcode AS itemcode, i.abmengineermaterialid AS material " +
            "FROM dynamic.tsproductionorder o JOIN dynamic.msitem i ON i.id = o.itemid " +
            "WHERE o.id IN (" + marks + ")", *orderIds)
        for (ir in itemRows) { itemByOrder[ir.orderid.toString()] = ir }
    }

    def badLines = new LinkedHashSet<String>()
    def rowNo = 0
    for (r in detailRows) {
        rowNo++
        def oid = (r.tsproductionorderid instanceof Map) ? r.tsproductionorderid.id : r.tsproductionorderid
        def item = (oid != null && oid.toString().trim() != "") ? itemByOrder[new BigDecimal(oid.toString()).longValue().toString()] : null
        if (item == null) {
            badLines << "Row ${rowNo}: Production Order / product not found".toString()
            continue
        }
        def itemMat = (item.material ?: "").toString().trim()
        if (itemMat == "") {
            badLines << "${item.itemcode} (product material is empty)".toString()
        } else if (!itemMat.equalsIgnoreCase(heatMaterial)) {
            badLines << "${item.itemcode} (product material: ${itemMat})".toString()
        }
    }

    if (!badLines.isEmpty()) {
        showError("Material Mismatch",
            "Heat material <b>${heatMaterial}</b> does not match the product material in the detail:<br/>" +
            badLines.collect { "&bull; " + it }.join("<br/>") +
            "<br/><br/>Please choose a Heat ID with the same material, or remove the mismatching rows.")
        return false
    }
}
