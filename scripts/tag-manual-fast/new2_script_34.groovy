def manualState = header.ismanualtag?.id ? true : false
// Tag Replacement: tag baru <tag terpilih>-R<n>, order & isunique dari tag terpilih, Quantity Tag diinput manual
if (header.isreplacement) {
    def replaceTagId = header.replacetagid?.id
    if (!replaceTagId) {
        showError("Tag Replacement", "Please select the tag to be replaced")
        return
    }
    // Isi tag pengganti = Quantity Process (Quantity Tag selalu 1); terisi dari tag asal saat Replace Tag dipilih
    def replQty = header.quantityperbox?.id
    if (!replQty || replQty <= 0) {
        showError("Tag Replacement", "Empty Quantity Process")
        return
    }
    showYesNoDialog("Tag Replacement", "Are you sure to generate the replacement tag?") {
        ->
            executeProcedure("fast_replace_production_tag", {
                boolean success ->
                if (success) {
                    clearForm()
                    setElementVisible('replacetagid', false)
                    // kembali ke keadaan mode manual (clearForm mengosongkan semua nilai)
                    setElementValue('ismanualtag', manualState)
                    setElementVisible('tagno', manualState)
                    setElementReadonly('quantity', manualState)
                    if (manualState) {
                        setElementValue('quantity', 1)
                    }
                    showSuccess("Success", "Replacement tag has been generated")
                } else {
                    showError("Failed", "Something's wrong while processing Tag Replacement")
                }
            }, ctx.getUserId(), replaceTagId, replQty)
    }
    return
}
// 1. Ambil nilai prodId dengan pengecekan tipe (agar aman dari error Long.idno)
def prodId = (header.tsproductionorderid instanceof Map) ?
    header.tsproductionorderid.id :
(header.tsproductionorderid_idno ?: (header.tsproductionorderid ?: header.id))

if (!prodId || !header.quantity || header.quantity == 0) {
    showError("Peringatan", "Empty Production Id or Quantity")
    return
}
// Batas jumlah tag per proses (maks. 500)
if (header.quantity.id > 500) {
    showError("Peringatan", "Maximum 500 tags per generate. Quantity Tag entered: " + header.quantity.id)
    return
}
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
def isSerial = header.isunique.id
def tagTypeHtml = isSerial
? "<span style='color: red; font-size: 30px'>SERIAL ?</span>"
: "<span style='color: red; font-size: 30px'>BATCH ?</span>"
if (header.overmake) {
    showYesNoDialog("Generate Production Tag", "Are you sure to proceed the production tag " + tagTypeHtml) {
        ->
            executeProcedure("fast_generate_production_tag", {
                boolean success ->
                if (success) {
                    //    header.tsproductionorderid = null
                    //    header.tsproductionorderid_idno = null
                    //    header.quantity = 0
                    //    header.quantityperbox = 0
                    //    header.itemcode = null
                    //    refreshForm() // Perintahkan UI layar untuk memperbarui tampilan sesuai nilai header di atas
                    clearForm()
                    showSuccess("Success", "Production tag has been generated")
                } else {
                    showError("Failed", "Something's wrong while processing Production Tag")
                }
            }, ctx.getUserId(), // Argumen 1: puserid (character varying)
                             prodId, // Argumen 2: ptsproductionorderid (bigint)
                             isSerial, // Argumen 3: pisunique (boolean)
                             header.quantityperbox,
                             header.quantity.id
                            )
    }
} else {
    if (header.reminderqty <= 0) {
        showError("Gagal", "Reminder Qty is less than 0, can not generate tag. Please tick Overmake!")
        return
    }
    if (header.reminderqty > (header.quantity * header.quantityperbox)) {
        showYesNoDialog("Generate Production Tag", "Are you sure to proceed the production tag " + tagTypeHtml) {
            ->
                executeProcedure("fast_generate_production_tag", {
                    boolean success ->
                    if (success) {
                        //         header.tsproductionorderid = null
                        //         header.tsproductionorderid_idno = null
                        //         header.quantity = 0
                        //         header.quantityperbox = 0
                        //         header.itemcode = null
                        //         refreshForm() // Perintahkan UI layar untuk memperbarui tampilan sesuai nilai header di atas
                        clearForm()
                        showSuccess("Success", "Production tag has been generated")
                    } else {
                        showError("Failed", "Something's wrong while processing Production Tag")
                    }
                }, ctx.getUserId(), // Argumen 1: puserid (character varying)
                                 prodId, // Argumen 2: ptsproductionorderid (bigint)
                                 isSerial, // Argumen 3: pisunique (boolean)
                                 header.quantityperbox,
                                 header.quantity.id
                                )
        }
    } else {
        showYesNoDialog("Generate Production Tag", "Are you sure to proceed the production tag " + tagTypeHtml) {
            ->
                //  msgBox(isSerial)
                executeProcedure("fast_generate_production_tag", {
                    boolean success ->
                    if (success) {
                        // header.tsproductionorderid = null
                        // header.tsproductionorderid_idno = null
                        // header.quantity = 0
                        // header.quantityperbox = 0
                        // header.itemcode = null
                        // refreshForm() // Perintahkan UI layar untuk memperbarui tampilan sesuai nilai header di atas
                        clearForm()
                        showSuccess("Success", "Production tag has been generated")
                    } else {
                        showError("Failed", "Something's wrong when processing Production Tag")
                    }
                }, ctx.getUserId(), // Argumen 1: puserid (character varying)
                                 prodId, // Argumen 2: ptsproductionorderid (bigint)
                                 isSerial, // Argumen 3: pisunique (boolean)
                                 header.quantityperbox,
                                 header.quantity.id,
                                 header.reminderqty
                                )
        }}
}
