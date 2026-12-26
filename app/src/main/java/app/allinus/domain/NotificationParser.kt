package app.allinus.domain

data class ParsedNotification(
    val amountCents: Long?,
    val currency: String,
    val direction: TxDirection?,
    val merchant: String?,
    val last4: String?,
    val looksLikeTransfer: Boolean,
    val looksLikeSalary: Boolean,
    val looksLikeRepayment: Boolean,
    val confident: Boolean,
)

enum class TxDirection { IN, OUT }

object NotificationParser {
    private val amountRegex = Regex(
        """(?i)(?:HKD|HK\$|\$|USD|CNY|RMB)\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)|([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})|[0-9]+\.[0-9]{1,2})\s*(?:HKD|港幣|港元)""",
    )
    private val last4Regex = Regex("""(?:尾數|ending|末四位|卡號)\D*([0-9]{4})""")
    private val merchantAfterAmount = Regex(
        """(?i)(?:HKD|HK\$|\$)\s*[0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?\s+(.+)""",
    )
    private val incomeWords = listOf("收到", "入帳", "入賬", "存入", "轉入", "收款", "credited", "received", "refund", "退款", "薪金", "出糧")
    private val expenseWords = listOf("付款", "簽賬", "簽帳", "扣除", "支出", "消費", "paid", "purchase", "spent", "繳費", "扣賬", "扣帳", "octopus")
    private val transferWords = listOf("轉帳", "轉賬", "增值", "top up", "top-up", "fps", "轉數快", "還款", "repayment")
    private val salaryWords = listOf("薪金", "出糧", "salary", "payroll", "工資")
    private val repayWords = listOf("還款", "repayment", "繳付信用卡", "credit card payment")
    private val balanceMarkers = listOf("餘額", "结余", "結餘", "balance", "available")

    fun paymentText(title: String?, text: String?): String {
        val lines = listOfNotNull(title, text)
            .flatMap { it.split('\n', '\r') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { line -> balanceMarkers.any { marker -> line.contains(marker, ignoreCase = true) } }
        return lines.joinToString(" ").trim()
    }

    fun parse(title: String?, text: String?): ParsedNotification {
        val haystack = paymentText(title, text).ifBlank {
            listOfNotNull(title, text).joinToString(" ").trim()
        }
        val amountMatch = amountRegex.find(haystack)
        val amountRaw = amountMatch?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
        val amountCents = amountRaw?.let { Money.parseToCents(it) }
        val currency = when {
            haystack.contains("USD", true) -> "USD"
            haystack.contains("CNY", true) || haystack.contains("RMB", true) -> "CNY"
            else -> "HKD"
        }
        val lower = haystack.lowercase()
        val income = incomeWords.any { lower.contains(it.lowercase()) }
        val expense = expenseWords.any { lower.contains(it.lowercase()) }
        val direction = when {
            income && !expense -> TxDirection.IN
            expense && !income -> TxDirection.OUT
            income && expense -> null
            else -> TxDirection.OUT
        }
        val last4 = last4Regex.find(listOfNotNull(title, text).joinToString(" "))?.groupValues?.getOrNull(1)
        val merchant = merchantAfterAmount.find(haystack)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            ?: title?.takeIf { it.isNotBlank() && it.length <= 40 }
        val confident = amountCents != null && amountCents > 0 && direction != null
        return ParsedNotification(
            amountCents = amountCents,
            currency = currency,
            direction = direction,
            merchant = merchant,
            last4 = last4,
            looksLikeTransfer = transferWords.any { lower.contains(it.lowercase()) },
            looksLikeSalary = salaryWords.any { lower.contains(it.lowercase()) },
            looksLikeRepayment = repayWords.any { lower.contains(it.lowercase()) },
            confident = confident,
        )
    }
}
