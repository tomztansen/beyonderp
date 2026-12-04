// Sync Incoming dari Purchase Agreement: membuat baris untuk PO Line / sisa agreement yang belum punya baris.
// Baris & isian user tidak diubah. Hasil dibaca dari dynamic.incoming_sync_log (pesan galat prosedur tidak sampai ke layar).
showYesNoDialog("Sync Incoming", "Create Incoming rows for Purchase Agreement items that do not have a row yet?<br/>Existing rows and your input are not changed.") {
    ->
    executeProcedure("incoming_sync", {
        boolean success ->
        if (!success) {
            showError("Failed", "Sync failed. No rows were created.")
            return
        }
        def runId = db.getValue("SELECT max(run_id) FROM dynamic.incoming_sync_log WHERE run_by = ?", ctx.getUserId())
        if (runId == null) {
            showError("Sync", "Sync finished but no result was found in the log.")
            return
        }
        def counts = [:]
        for (r in db.queryForList("SELECT kind, sum(coalesce(n, 1)) AS n FROM dynamic.incoming_sync_log WHERE run_id = ? GROUP BY kind", runId)) {
            counts[r.kind] = r.n
        }
        def problems = db.queryForList("SELECT kind, message FROM dynamic.incoming_sync_log WHERE run_id = ? AND kind IN ('DUP_BL','DUP_PIB','ORPHAN_PO','ORPHAN_AGREEMENT','PO_CANCELED','MULTI_AGREEMENT') ORDER BY id LIMIT 15", runId)
        def problemCount = (db.getValue("SELECT count(*) FROM dynamic.incoming_sync_log WHERE run_id = ? AND kind IN ('DUP_BL','DUP_PIB','ORPHAN_PO','ORPHAN_AGREEMENT','PO_CANCELED','MULTI_AGREEMENT')", runId) ?: 0) as long
        def html = "PO Line rows created: <b>" + (counts['CREATED_PO'] ?: 0) + "</b><br/>" +
                   "Agreement remainder rows created: <b>" + (counts['CREATED_REMAINDER'] ?: 0) + "</b><br/>" +
                   "Total rows in Incoming: <b>" + (counts['TOTAL_ROWS'] ?: 0) + "</b>"
        if (problemCount > 0) {
            html += "<br/><br/><b>Please check (" + problemCount + "):</b><br/>" + problems.collect { "&bull; " + it.message }.join("<br/>")
            if (problemCount > problems.size()) {
                html += "<br/>&hellip; and " + (problemCount - problems.size()) + " more"
            }
            showError("Sync finished with warnings", html)
        } else {
            showSuccess("Sync finished", html)
        }
        refreshForm()
    }, ctx.getUserId())
}
