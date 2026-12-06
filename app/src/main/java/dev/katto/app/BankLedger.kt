package dev.katto.app

import java.text.Normalizer
import java.util.Locale

/** Scopes a provider transaction to its account, including when IDs collide across accounts. */
data class BankTransactionKey(val accountId: String, val transactionId: String)

/** The original movement determines which categories can be selected on later edits. */
enum class BankCategoryDirection { DEBIT, CREDIT, ADJUSTMENT, PAYMENT }

/** Projects the private bank cache for display without creating rows in the manual ledger. */
object BankLedger {
    const val OWN_TRANSFER = "bank-own-transfer"
    const val CARD_PAYMENT = "card-payment"
    const val REFUND = "bank-refund"
    const val CARD_CREDIT = "bank-card-credit"
    const val REVIEW_EXPENSE = "bank-review-expense"
    const val REVIEW_INCOME = "bank-review-income"

    private const val INVESTMENTS = "bank-investments"
    private const val LOANS = "bank-loans"
    private val movementCategories = setOf(OWN_TRANSFER, CARD_PAYMENT, REFUND, CARD_CREDIT, INVESTMENTS, LOANS)
    private val reviewCategories = setOf(REVIEW_EXPENSE, REVIEW_INCOME)

    val categories = listOf(
        Category(OWN_TRANSFER, "Entre contas próprias", "#04704E", icon = "repeat"),
        Category(CARD_PAYMENT, "Pagamento de fatura", "#04704E", icon = "banknote"),
        Category(REFUND, "Estornos", "#04704E", icon = "repeat"),
        Category(CARD_CREDIT, "Créditos no cartão", "#04704E", icon = "banknote"),
        Category(REVIEW_EXPENSE, "A classificar", "#04704E"),
        Category(REVIEW_INCOME, "Entradas a classificar", "#04704E", group = "income"),
        Category("bank-salary", "Salário", "#04704E", icon = "banknote", group = "income"),
        Category("bank-retirement", "Aposentadoria", "#04704E", icon = "banknote", group = "income"),
        Category("bank-yield", "Rendimentos", "#04704E", icon = "banknote", group = "income"),
        Category("bank-fees", "Tarifas e juros", "#04704E", icon = "banknote"),
        Category("bank-shopping", "Compras", "#04704E", icon = "shopping-bag", group = "lifestyle"),
        Category("bank-services", "Serviços", "#04704E"),
        Category("bank-education", "Educação", "#04704E", icon = "school"),
        Category("bank-travel", "Viagens", "#04704E", icon = "plane", group = "lifestyle"),
        Category("bank-taxes", "Impostos", "#04704E", icon = "banknote"),
        Category("bank-insurance", "Seguros", "#04704E"),
        Category("bank-donations", "Doações", "#04704E"),
        Category(LOANS, "Empréstimos e financiamentos", "#04704E", icon = "banknote"),
        Category(INVESTMENTS, "Investimentos", "#04704E", icon = "banknote"),
        Category("bank-cashback", "Cashback", "#04704E", icon = "banknote", group = "income"),
        Category("bank-legal", "Obrigações legais", "#04704E"),
        Category("bank-betting", "Apostas", "#04704E", group = "lifestyle"),
    )

    fun entryId(key: BankTransactionKey): String = "pluggy:${key.accountId}:${key.transactionId}"

    fun transactionKey(entry: Entry): BankTransactionKey? {
        if (entry.bankAccountId.isEmpty()) return null
        val prefix = "pluggy:${entry.bankAccountId}:"
        val transactionId = entry.id.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)
        return transactionId?.takeIf { it.isNotEmpty() }?.let { BankTransactionKey(entry.bankAccountId, it) }
    }

    fun categoryChoices(entry: Entry, categories: List<Category>): List<Category> {
        val direction = entry.bankCategoryDirection ?: return emptyList()
        return categories.filter { isAllowed(it, direction) }
    }

    internal fun isAllowed(category: Category, direction: BankCategoryDirection): Boolean = when (direction) {
        BankCategoryDirection.PAYMENT -> category.id == CARD_PAYMENT
        BankCategoryDirection.DEBIT, BankCategoryDirection.ADJUSTMENT -> category.id in movementCategories || category.group != "income"
        BankCategoryDirection.CREDIT -> category.id in movementCategories || category.group == "income"
    }

    internal fun inferRuleDirection(categoryId: String, categories: List<Category>): BankCategoryDirection? = when (categoryId) {
        CARD_PAYMENT -> BankCategoryDirection.PAYMENT
        REFUND, CARD_CREDIT -> BankCategoryDirection.ADJUSTMENT
        else -> {
            val category = (categories + this.categories).associateBy(Category::id)[categoryId]
            when {
                category == null || categoryId in movementCategories -> null
                category.group == "income" -> BankCategoryDirection.CREDIT
                else -> BankCategoryDirection.DEBIT
            }
        }
    }

    fun project(
        snapshot: BankSnapshot,
        categories: List<Category>,
        overrides: Map<BankTransactionKey, String> = emptyMap(),
    ): List<Entry> {
        val accounts = snapshot.accounts.associateBy { it.id }
        val available = (categories + this.categories).associateBy { it.id }
        val seen = HashSet<BankTransactionKey>()
        return snapshot.transactions.mapNotNull { transaction ->
            val account = accounts[transaction.accountId] ?: return@mapNotNull null
            if (transaction.amountMinor <= 0) return@mapNotNull null
            val key = BankTransactionKey(transaction.accountId, transaction.id)
            if (!seen.add(key)) return@mapNotNull null
            val incoming = transaction.direction == "CREDIT"
            val operation = transaction.operationType
            val fixedMovement = when {
                operation == "PAGAMENTO_FATURA" -> CARD_PAYMENT
                operation == "ESTORNO" -> REFUND
                else -> null
            }
            val providerCategory = providerCategory(transaction)
            val creditOnCard = incoming && account.type == "CREDIT"
            val installment = transaction.installments.takeIf {
                !incoming && account.type == "CREDIT" && operation !in setOf("OPERACOES_CREDITO_CONTRATADAS_CARTAO", "TARIFA")
            }
            val categoryDirection = when {
                fixedMovement == CARD_PAYMENT || creditOnCard && providerCategory == CARD_PAYMENT -> BankCategoryDirection.PAYMENT
                fixedMovement == REFUND || creditOnCard -> BankCategoryDirection.ADJUSTMENT
                incoming -> BankCategoryDirection.CREDIT
                else -> BankCategoryDirection.DEBIT
            }
            val kindForTags = if (incoming) "income" else "expense"
            val tag = when {
                fixedMovement != null || creditOnCard -> null
                incoming && (operation in salaryOperations || providerCategory == "bank-salary") -> RecurringTag.SALARY
                providerCategory in movementCategories -> null
                incoming && providerCategory != null && providerCategory != "income" -> null
                incoming && operation == "RENDIMENTO_APLIC_FINANCEIRA" -> null
                else -> RecurringTag.detect(kindForTags, transaction.category.orEmpty(), transaction.description)
            }
            val suggested = when {
                fixedMovement != null -> fixedMovement
                creditOnCard -> providerCategory?.takeIf { it in movementCategories } ?: CARD_CREDIT
                incoming && operation == "RENDIMENTO_APLIC_FINANCEIRA" -> "bank-yield"
                tag == RecurringTag.SALARY -> tag.category
                !incoming && (operation in feeOperations || providerCategory == "bank-fees") -> "bank-fees"
                operation == "RESGATE_APLIC_FINANCEIRA" -> INVESTMENTS
                operation == "OPERACAO_CREDITO" -> LOANS
                providerCategory in movementCategories -> providerCategory
                incoming -> providerCategory?.takeIf { available[it]?.group == "income" }
                else -> providerCategory?.takeIf { available[it]?.group != "income" } ?: tag?.category
            }?.takeIf { it in available }
            val override = overrides[key]?.takeIf { id -> available[id]?.let { isAllowed(it, categoryDirection) } == true }
            val category = override ?: suggested ?: when {
                installment != null && fixedMovement == null -> "bank-shopping"
                incoming -> REVIEW_INCOME
                else -> REVIEW_EXPENSE
            }
            val transfer = fixedMovement != null || creditOnCard || category in movementCategories
            Entry(
                id = entryId(key),
                title = transaction.description.take(160).trimEnd(),
                amount = transaction.amountMinor,
                kind = when {
                    transfer -> "transfer"
                    incoming -> "income"
                    else -> "expense"
                },
                date = transaction.occurredOn,
                category = category,
                paid = transaction.status == "POSTED",
                transferIn = transfer && incoming,
                bankAccountId = account.id,
                bankIsCard = account.type == "CREDIT",
                bankInstallment = installment.takeIf { !transfer },
                recurringTag = when {
                    transfer -> null
                    incoming && category == "bank-salary" -> RecurringTag.SALARY
                    tag == RecurringTag.SALARY -> null
                    else -> tag
                },
                bankCurrency = transaction.currency,
                bankStatus = transaction.status,
                bankCategoryDirection = categoryDirection,
                bankNeedsReview = category in reviewCategories ||
                    override == null && (category in setOf(REFUND, CARD_CREDIT) || installment != null && suggested == null),
            )
        }
    }

    private val salaryOperations = setOf("FOLHA_PAGAMENTO", "PORTABILIDADE_SALARIO")
    private val feeOperations = setOf(
        "PACOTE_TARIFA_SERVICOS", "TARIFA_SERVICOS_AVULSOS", "ENCARGOS_JUROS_CHEQUE_ESPECIAL", "TARIFA",
    )
    private val diacritics = Regex("\\p{M}+")

    private fun providerCategory(transaction: BankTransaction): String? {
        val label = transaction.category?.let {
            diacritics.replace(Normalizer.normalize(it, Normalizer.Form.NFD), "").trim().lowercase(Locale.ROOT)
        }
        return transaction.categoryId?.let(::categoryFromId) ?: categoryLabels[label]
    }

    // Specific IDs precede their broad families. The provider catalog (GET /categories)
    // assigns 05090000 to third-party transfers and 05100000 to card payments.
    private fun categoryFromId(id: String): String? = when (id) {
        "01010000" -> "bank-salary"
        "01020000" -> "bank-retirement"
        "02010000", "02020000" -> "bank-fees"
        "03060000" -> "bank-yield"
        "04000000", "04010000", "04020000", "04030000" -> OWN_TRANSFER
        "05100000" -> CARD_PAYMENT
        "08090000" -> "bank-cashback"
        "09010000" -> "leisure"
        "09020000", "09030000" -> "subscriptions"
        else -> when (id.take(4)) {
            "0702" -> "bank-education"
            "0704" -> "leisure"
            else -> categoryFamilies[id.take(2)]
        }
    }

    private val categoryFamilies = mapOf(
        "01" to "income", "02" to LOANS, "03" to INVESTMENTS,
        "06" to "bank-legal", "07" to "bank-services", "08" to "bank-shopping",
        "09" to "bank-services", "10" to "food", "11" to "food", "12" to "bank-travel",
        "13" to "bank-donations", "14" to "bank-betting", "15" to "bank-taxes", "16" to "bank-fees",
        "17" to "home", "18" to "health", "19" to "transport", "20" to "bank-insurance", "21" to "leisure",
    )

    private val categoryLabels = buildMap {
        fun labels(category: String, vararg values: String) = values.forEach { put(it, category) }
        labels(OWN_TRANSFER, "same person transfer", "same person transfer - cash", "same person transfer - pix",
            "same person transfer - ted", "transferencia mesma titularidade", "transferencia mesma titularidade - dinheiro",
            "transferencia mesma titularidade - pix", "transferencia mesma titularidade - ted")
        labels(CARD_PAYMENT, "credit card payment", "pagamento de cartao de credito", "pagamento de fatura")
        labels("income", "income", "renda", "entrepreneurial activities", "government aid", "non-recurring income")
        labels("bank-salary", "salary", "salary/pro-labore", "salario", "salario/pro-labore")
        labels("bank-retirement", "retirement", "aposentadoria")
        labels("bank-cashback", "cashback")
        labels(INVESTMENTS, "investments", "investimentos", "automatic investment", "fixed income", "mutual funds",
            "variable income", "margin", "pension")
        labels("bank-legal", "legal obligations", "obrigacoes legais", "blocked balances", "alimony")
        labels("bank-betting", "gambling", "apostas", "lottery", "online bet")
        labels("bank-yield", "proceeds interests and dividends", "proventos, juros e dividendos")
        labels("food", "groceries", "supermercado", "food and drinks", "alimentos e bebidas", "eating out", "food delivery")
        labels("home", "housing", "moradia", "rent", "aluguel", "houseware", "urban land and building tax",
            "utilities", "contas de consumo", "water", "electricity", "gas")
        labels("transport", "transportation", "transporte", "taxi and ride-hailing", "public transportation", "car rental",
            "bicycle", "automotive", "gas stations", "parking", "tolls and in-vehicle payment", "vehicle ownership taxes and fees",
            "vehicle maintenance", "traffic tickets")
        labels("health", "healthcare", "saude", "dentist", "pharmacy", "farmacia", "optometry", "hospital clinics and labs")
        labels("leisure", "leisure", "lazer", "tickets", "stadiums and arenas", "landmarks and museums", "cinema, theater and concerts", "gaming")
        labels("subscriptions", "video streaming", "music streaming", "streaming de video", "streaming de musica")
        labels("bank-shopping", "shopping", "compras", "online shopping", "electronics", "pet supplies and vet", "clothing",
            "kids and toys", "bookstore", "sports goods", "office supplies")
        labels("bank-services", "services", "servicos", "telecommunications", "internet", "mobile", "tv", "digital services",
            "wellness and fitness", "gyms and fitness centers", "sports practice", "wellness")
        labels("bank-education", "education", "educacao", "online courses", "university", "school", "kindergarten")
        labels("bank-travel", "travel", "viagens", "airport and airlines", "accommodation", "accomodation", "mileage programs", "bus tickets")
        labels("bank-taxes", "taxes", "impostos", "income taxes", "taxes on investments", "tax on financial operations")
        labels("bank-insurance", "insurance", "seguros", "life insurance", "home insurance", "health insurance", "vehicle insurance")
        labels("bank-donations", "donations", "doacoes")
        labels("bank-fees", "bank fees", "tarifas bancarias", "account fees", "wire transfer fees and atm fees", "credit card fees",
            "late payment and overdraft costs", "interests charged")
        labels(LOANS, "loans and financing", "emprestimos e financiamentos", "loans", "financing", "real estate financing",
            "vehicle financing", "student loan")
    }
}
