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
def isSerial = header.isunique.id
def tagTypeHtml = isSerial
    ? "<span style='color: red; font-size: 30px'>SERIAL ?</span>"
    : "<span style='color: red; font-size: 30px'>BATCH ?</span>"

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
    note      : noteText ?: null
])

showYesNoDialog("Generate Production tag", "Are you sure to proceed the production tag " + tagTypeHtml) {
    ->
    executeProcedure("generate_production_tag_v2", {
        boolean success ->
        if (success) {
            clearForm()
            showSuccess("Success", "Production tag has been generated")
        } else {
            showError("Failed", "There's something wrong while processing Production Tag")
        }
    }, payload)
}
