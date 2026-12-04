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
// Note (opsional, maks. 1000 karakter; kosong disimpan sebagai NULL)
def noteText = header.note?.id?.toString()?.trim()
if (noteText && noteText.length() > 1000) {
    showError("Peringatan", "Note is too long (maximum 1000 characters, entered: " + noteText.length() + ")")
    return
}

// Mode nomor tag manual (checkbox "Manual Tag No"): nomor diketik user, hanya 1 tag.
// Mode ditentukan script ON_LOAD_NEW; di sini hanya membaca nilai checkbox.
def manualMode = header.ismanualtag?.id ? true : false
def manualTagNo = null
if (manualMode) {
    manualTagNo = header.tagno?.id?.toString()?.trim()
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
    if (new BigDecimal(header.quantity.id.toString()).compareTo(BigDecimal.ONE) != 0) {
        showError("Peringatan", "Manual Tag No can only generate 1 tag. Quantity Tag must be 1")
        return
    }
    def dupNo = db.getValue("SELECT idno FROM dynamic.thproductiontag WHERE lower(btrim(idno)) = lower(?) LIMIT 1", manualTagNo)
    if (dupNo != null) {
        showError("Duplicate Tag No", "Tag No <b>" + dupNo + "</b> already exists. Please enter another number.")
        return
    }
}

def isSerial = header.isunique.id
def tagTypeHtml = isSerial
    ? "<span style='color: red; font-size: 30px'>SERIAL ?</span>"
    : "<span style='color: red; font-size: 30px'>BATCH ?</span>"
def tagNoHtml = manualTagNo ? "<br/>Tag No: <b>" + manualTagNo + "</b>" : ""

// qtyOrdered null  -> semua tag penuh (isi per box)
// qtyOrdered terisi -> tag terakhir diisi sisa (lihat dynamic.generate_production_tag_v2)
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

// executeProcedure hanya meneruskan maks. 6 argumen posisi, jadi parameter dikirim sebagai JSON
def toNum = { v -> (v instanceof Number) ? new BigDecimal(v.toString()) : null }
def orderIdVal = (prodId instanceof Number) ? ((Number) prodId).longValue() : prodId.toString().trim().toLong()
def payload = JsonOutput.toJson([
    orderId   : orderIdVal,
    isUnique  : isSerial ? true : false,
    qtyPerBox : toNum(header.quantityperbox?.id),
    totalBoxes: toNum(header.quantity.id),
    qtyOrdered: toNum(qtyOrdered),
    note      : noteText ?: null,
    tagNo     : manualTagNo
])

showYesNoDialog("Generate Production tag", "Are you sure to proceed the production tag " + tagTypeHtml + tagNoHtml) {
    ->
    executeProcedure("generate_production_tag_v2", {
        boolean success ->
        if (success) {
            clearForm()
            // clearForm mengosongkan semua nilai: kembalikan penanda mode & Quantity Tag
            setElementValue('ismanualtag', manualMode)
            if (manualMode) {
                setElementValue('quantity', 1)
            }
            showSuccess("Success", "Production tag has been generated")
        } else {
            showError("Failed", "There's something wrong while processing Production Tag")
        }
    }, payload)
}
