    private fun toAsciiDigits(s: String): String {
        val sb = StringBuilder()
        for (c in s) sb.append(if (c in '\u09E6'..'\u09EF') ('0' + (c - '\u09E6')) else c)
        return sb.toString()
    }

    private fun render(list: List<String>) {
        if (list.isEmpty()) { panel.text = "স্ক্রিনে কোনো সংখ্যা পাওয়া যায়নি"; return }
        val small = list.filter { it.toDouble() < 2.0 }
        val big = list.filter { it.toDouble() >= 2.0 }
        val freq = list.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        val max = freq.first().value

        val sb = StringBuilder()
        sb.append("মোট: ${list.size}\n")
        sb.append("ছোট (<২.০০): ${small.size}   বড় (≥২.০০): ${big.size}\n")
        sb.append("──────────\n")
        freq.take(8).forEach { (k, v) ->
            val bar = "█".repeat((v * 10 / max).coerceAtLeast(1))
            sb.append("$k  $bar $v\n")
        }
        sb.append("──────────\n")
        sb.append("সবচেয়ে বেশি: ${freq.first().key} (${freq.first().value} বার)\n")
        val need = if (small.size > big.size) "বড়" else "ছোট"
        sb.append("এখন কম আছে: $need সংখ্যা\n")
        sb.append("(এটি শুধু গণনা, ভবিষ্যদ্বাণী নয়)")
        panel.text = sb.toString()
    }

    override fun onInterrupt() {}
    override fun onDestroy() {
        super.onDestroy()
        if (::panel.isInitialized) wm.removeView(panel)
    }
}
