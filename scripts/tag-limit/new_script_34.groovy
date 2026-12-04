// Tag Replacement: tag baru <tag terpilih>-R<n>, order & isunique dari tag terpilih, Quantity Tag diinput manual
if (header.isreplacement) {
    def replaceTagId = header.replacetagid?.id
    if (!replaceTagId) {
        showError("Tag Replacement", "Please select the tag to be replaced")
        return
    }
    if (!header.quantity || header.quantity == 0) {
        showError("Tag Replacement", "Empty Quantity")
        return
    }
    showYesNoDialog("Tag Replacement", "Are you sure to generate the replacement tag?") {
        ->
            executeProcedure("fast_replace_production_tag", {
                boolean success ->
                if (success) {
                    clearForm()
                    setElementVisible('replacetagid', false)
                    showSuccess("Success", "Replacement tag has been generated")
                } else {
                    showError("Failed", "Something's wrong while processing Tag Replacement")
                }
            }, ctx.getUserId(), replaceTagId, header.quantity.id)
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
