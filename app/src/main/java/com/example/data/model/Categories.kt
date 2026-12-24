package com.example.data.model

object Categories {
    val ALL_CATEGORIES = listOf(
        "Makanan & Minuman",
        "Sayur & Buah",
        "Sembako",
        "Fashion",
        "Elektronik",
        "Bangunan",
        "Lainnya"
    )

    val ALL_UNITS = listOf(
        "pcs",
        "kg",
        "gram",
        "pack",
        "dus",
        "lusin",
        "meter",
        "liter",
        "Lainnya"
    )

    fun mergeWithCustomCategories(
        customCategories: List<String>,
        extraSelected: String? = null
    ): List<String> = mergePreservingOtherLast(ALL_CATEGORIES, customCategories, extraSelected)

    fun mergeWithCustomUnits(
        customUnits: List<String>,
        extraSelected: String? = null
    ): List<String> = mergePreservingOtherLast(ALL_UNITS, customUnits, extraSelected)

    private fun mergePreservingOtherLast(
        defaults: List<String>,
        customs: List<String>,
        extraSelected: String?
    ): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()

        fun addIfUnique(raw: String?) {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return
            val key = trimmed.lowercase()
            if (seen.add(key)) {
                result.add(trimmed)
            }
        }

        defaults.filterNot { it.equals("Lainnya", ignoreCase = true) }.forEach(::addIfUnique)
        customs.filterNot { it.equals("Lainnya", ignoreCase = true) }.forEach(::addIfUnique)
        if (!extraSelected.isNullOrBlank() && !extraSelected.equals("Semua", ignoreCase = true)) {
            addIfUnique(extraSelected)
        }
        if (defaults.any { it.equals("Lainnya", ignoreCase = true) }) {
            addIfUnique("Lainnya")
        }
        return result
    }

    val PAYMENT_METHODS = listOf(
        "Tunai",
        "Transfer",
        "QRIS",
        "Debit/Kredit",
        "Kasbon"
    )

    val EXPENSE_CATEGORIES = listOf(
        "Listrik & Air",
        "Sewa Tempat",
        "Gaji Karyawan",
        "Operasional & Plastik",
        "Transportasi & Logistik",
        "Perbaikan & Alat",
        "Lainnya"
    )

    fun mergeWithCustomExpenseCategories(
        customExpenseCategories: List<String>,
        extraSelected: String? = null
    ): List<String> = mergePreservingOtherLast(EXPENSE_CATEGORIES, customExpenseCategories, extraSelected)
}
