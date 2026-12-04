// Mode nomor tag MANUAL (checkbox "Manual Tag No", diatur ON_LOAD_NEW): nomor diketik user, hanya 1 tag.
// Mode sistem (checkbox tidak tercentang) melanjutkan ke kode lama di bawah tanpa perubahan.
if (manualState) {
    def manualTagNo = header.tagno?.id?.toString()?.trim()
    if (!manualTagNo) {
        showError("Peringatan", "Tag No is required")
        return
    }
    if (manualTagNo.length() > 30) {
        showError("Peringatan", "Tag No is too long (maximum 30 characters, entered: " + manualTagNo.length() + ")")
        return
    }
    if (manualTagNo.contains("<") || manualTagNo.contains(">")) {
        showError("Peringatan", "Tag No must not contain the characters < or >")
        return
    }
    if (manualTagNo ==~ /(?i)F\d{2}-\d{2}\/\d+/) {
        showError("Peringatan", "This number format is reserved for system-generated tags. Please enter another Tag No")
        return
    }
    if (new BigDecimal(header.quantity.id.toString()).compareTo(BigDecimal.ONE) != 0) {
        showError("Peringatan", "Manual Tag No can only generate 1 tag. Quantity Tag must be 1")
        return
    }
    // Nomor tag = nomor serial: cek di tag DAN serial (tanpa beda huruf besar/kecil)
    def dupTag = db.getValue("SELECT idno FROM dynamic.thproductiontag WHERE lower(btrim(idno)) = lower(?) LIMIT 1", manualTagNo)
    if (dupTag != null) {
        showError("Duplicate Tag No", "Tag No <b>" + dupTag + "</b> already exists (used by an existing tag). Please enter another number.")
        return
    }
    def dupSerial = db.getValue("SELECT idno FROM dynamic.tsproductionserial WHERE lower(btrim(idno)) = lower(?) LIMIT 1", manualTagNo)
    if (dupSerial != null) {
        showError("Duplicate Tag No", "Tag No <b>" + dupSerial + "</b> already exists (used by an existing serial). Please enter another number.")
        return
    }

    // qtyOrdered sama dengan 3 cabang kode lama: Overmake / sisa > qty*perbox -> null; selain itu sisa order
    def qtyOrdered = null
    if (!header.overmake) {
        if (header.reminderqty <= 0) {
            showError("Gagal", "Reminder Qty is less than 0, can not generate tag. Please tick Overmake!")
            return
        }
        if (!(header.reminderqty > header.quantity * header.quantityperbox)) {
            qtyOrdered = header.reminderqty.id
        }
    }
    def toNum = { v -> (v instanceof Number) ? new BigDecimal(v.toString()) : null }
    def orderIdVal = (prodId instanceof Number) ? ((Number) prodId).longValue() : prodId.toString().trim().toLong()
    def payload = JsonOutput.toJson([
        orderId   : orderIdVal,
        qtyPerBox : toNum(header.quantityperbox?.id),
        totalBoxes: toNum(header.quantity.id),
        qtyOrdered: toNum(qtyOrdered),
        tagNo     : manualTagNo
    ])
    showYesNoDialog("Generate Production Tag", "Are you sure to proceed the production tag?<br/>Tag No: <b>" + manualTagNo + "</b>") {
        ->
            executeProcedure("fast_generate_production_tag_v2", {
                boolean success ->
                if (success) {
                    clearForm()
                    // clearForm mengosongkan semua nilai: kembalikan penanda mode & Quantity Tag
                    setElementValue('ismanualtag', true)
                    setElementValue('quantity', 1)
                    showSuccess("Success", "Production tag has been generated")
                } else {
                    showError("Failed", "Something's wrong while processing Production Tag")
                }
            }, payload)
    }
    return
}
