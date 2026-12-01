/** Minimal bank DTOs; no account numbers, tax IDs or payment participants. */
export interface BankAccount {
  id: string;
  itemId: string;
  name: string;
  type: 'BANK' | 'CREDIT';
  subtype: string | null;
  currency: string;
  balanceMinor: number;
}

export interface BankTransaction {
  id: string;
  accountId: string;
  description: string;
  /** Non-negative magnitude. Direction remains explicit, including on cards. */
  amountMinor: number;
  direction: 'DEBIT' | 'CREDIT';
  status: 'PENDING' | 'POSTED';
  currency: string;
  /** Provider's civil date, not converted to the device's timezone. */
  occurredOn: string;
  updatedAt: string;
  /** Optional Pluggy enrichment. Availability depends on the provider plan. */
  categoryId?: string;
  category?: string;
  /** Institution operation code. A payment rail alone does not imply ownership. */
  operationType?: string;
  installments?: {
    number?: number;
    total?: number;
    purchaseDate?: string;
    billMonth?: string;
  };
}

export interface TransactionsPage { results: BankTransaction[]; nextAfter: string | null }

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const MAX_MINOR = 9_000_000_000_000n;
const MAX_ACCOUNTS = 100;
const MAX_TRANSACTIONS_PER_PAGE = 500;
const MAX_CURSOR = 4_096;
const OPERATION_TYPES = new Set([
  'TED', 'DOC', 'PIX', 'TRANSFERENCIA_MESMA_INSTITUICAO', 'BOLETO',
  'CONVENIO_ARRECADACAO', 'PACOTE_TARIFA_SERVICOS', 'TARIFA_SERVICOS_AVULSOS',
  'FOLHA_PAGAMENTO', 'DEPOSITO', 'SAQUE', 'CARTAO', 'ENCARGOS_JUROS_CHEQUE_ESPECIAL',
  'RENDIMENTO_APLIC_FINANCEIRA', 'PORTABILIDADE_SALARIO', 'RESGATE_APLIC_FINANCEIRA',
  'OPERACAO_CREDITO', 'PAGAMENTO', 'PAGAMENTO_FATURA', 'TARIFA',
  'OPERACOES_CREDITO_CONTRATADAS_CARTAO', 'ESTORNO', 'CASHBACK', 'OUTROS',
]);

function invalid(): never { throw new Error('Invalid normalized bank response.'); }
function record(value: unknown): Record<string, unknown> {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return invalid();
  return value as Record<string, unknown>;
}
function id(value: unknown): string {
  if (typeof value !== 'string' || !UUID.test(value) || value.length !== 36) return invalid();
  return value.toLowerCase();
}
function text(value: unknown, maximum: number): string {
  if (typeof value !== 'string' || !value.trim() || value.length > maximum
    || /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f]/.test(value)) return invalid();
  return value.trim();
}
function currency(value: unknown): string {
  if (typeof value !== 'string' || value.length !== 3 || !/^[A-Z]{3}$/.test(value)) return invalid();
  return value;
}
function enumValue<T extends string>(value: unknown, allowed: readonly T[]): T {
  if (typeof value !== 'string' || !allowed.includes(value as T)) return invalid();
  return value as T;
}

/** Decimal scaling through BigInt avoids binary multiplication and rounding. */
export function amountMinor(value: unknown): number {
  if (typeof value !== 'number' || !Number.isFinite(value)) return invalid();
  const match = /^(-?)(\d+)(?:\.(\d{1,2}))?$/.exec(String(value));
  if (!match) return invalid();
  const cents = BigInt(match[2]) * 100n + BigInt((match[3] ?? '').padEnd(2, '0'));
  if (cents > MAX_MINOR) return invalid();
  return Number(match[1] ? -cents : cents);
}

function civilDate(value: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  if (!match) return invalid();
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const days = [31, year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0) ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
  if (month < 1 || month > 12 || day < 1 || day > days[month - 1]) return invalid();
  return value;
}
export function timestamp(value: unknown): string {
  if (typeof value !== 'string') return invalid();
  const match = /^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2}):(\d{2})(?:\.\d{1,9})?(Z|[+-](\d{2}):(\d{2}))$/.exec(value);
  if (!match || match[0] !== value) return invalid();
  civilDate(match[1]);
  if (Number(match[2]) > 23 || Number(match[3]) > 59 || Number(match[4]) > 59
    || match[6] !== undefined && (Number(match[6]) > 23 || Number(match[7]) > 59)) return invalid();
  const parsed = new Date(value);
  if (!Number.isFinite(parsed.getTime())) return invalid();
  return parsed.toISOString();
}

/** Only an opaque decoded token is accepted; query strings and URLs are not. */
export function validateAfter(value: unknown): string {
  if (typeof value !== 'string' || value.length < 1 || value.length > MAX_CURSOR
    || /[^A-Za-z0-9+/_=-]/.test(value)) return invalid();
  return value;
}

function nextAfter(value: unknown, accountId: string): string | null {
  if (value === null) return null;
  if (typeof value !== 'string' || value.length > MAX_CURSOR + 100 || !value.startsWith('?')
    || value.includes('#')) return invalid();
  const query = new URLSearchParams(value.slice(1));
  const keys = [...query.keys()];
  if (keys.length !== 2 || query.getAll('accountId').length !== 1 || query.getAll('after').length !== 1
    || keys.some(key => key !== 'accountId' && key !== 'after') || id(query.get('accountId')) !== accountId) return invalid();
  return validateAfter(query.get('after'));
}

export function normalizeAccounts(value: unknown, itemId: string): BankAccount[] {
  const page = record(value);
  if (!Array.isArray(page.results) || page.results.length > MAX_ACCOUNTS) return invalid();
  // Accounts are documented as one complete Item collection. Never publish an
  // advertised partial collection or invent undocumented pagination semantics.
  if (page.page !== undefined && page.page !== 1
    || page.totalPages !== undefined && page.totalPages !== 1 && !(page.totalPages === 0 && page.results.length === 0)
    || page.total !== undefined && page.total !== page.results.length) return invalid();
  const accounts = page.results.map((value): BankAccount => {
    const account = record(value);
    const relatedItemId = id(account.itemId);
    if (relatedItemId !== itemId) return invalid();
    let subtype: string | null = null;
    if (account.subtype != null) {
      if (typeof account.subtype !== 'string' || !/^[A-Z][A-Z0-9_]{0,60}$/.test(account.subtype)
        || /[^A-Z0-9_]/.test(account.subtype)) return invalid();
      subtype = account.subtype;
    }
    return {
      id: id(account.id), itemId: relatedItemId, name: text(account.name, 160),
      type: enumValue(account.type, ['BANK', 'CREDIT']), subtype,
      currency: currency(account.currencyCode), balanceMinor: amountMinor(account.balance),
    };
  });
  if (new Set(accounts.map(account => account.id)).size !== accounts.length) return invalid();
  return accounts;
}

function installmentDetails(value: unknown): BankTransaction['installments'] {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return undefined;
  const metadata = value as Record<string, unknown>;
  const paymentType = metadata.paymentType;
  if (paymentType === 'SINGLE' || paymentType === 'A_VISTA' || metadata.otherCreditsType || metadata.feeType) return undefined;
  const total = metadata.totalInstallments;
  const number = metadata.installmentNumber;
  const validTotal = typeof total === 'number' && Number.isInteger(total) && total >= 2 && total <= 360;
  if (!validTotal && paymentType !== 'INSTALLMENT' && paymentType !== 'A_PRAZO') return undefined;
  const validNumber = validTotal && typeof number === 'number' && Number.isInteger(number) && number >= 1 && number <= total;
  let purchaseDate: string | undefined;
  try {
    if (typeof metadata.purchaseDate === 'string') {
      const date = metadata.purchaseDate;
      if (date.length !== 10) timestamp(date);
      purchaseDate = civilDate(date.slice(0, 10));
    }
  } catch {
    // An invalid optional date must not discard a valid bank movement.
  }
  const forecast = metadata.billForecastDate;
  const billMonth = typeof forecast === 'string' && /^\d{4}-(0[1-9]|1[0-2])$/.test(forecast) ? forecast : undefined;
  return {
    ...(validNumber ? { number } : {}),
    ...(validTotal ? { total } : {}),
    ...(purchaseDate ? { purchaseDate } : {}),
    ...(billMonth ? { billMonth } : {}),
  };
}

export function normalizeTransactionsPage(value: unknown, accountId: string, fallbackCurrency?: string): TransactionsPage {
  if (fallbackCurrency !== undefined) currency(fallbackCurrency);
  const page = record(value);
  if (!Array.isArray(page.results) || page.results.length > MAX_TRANSACTIONS_PER_PAGE) return invalid();
  const results = page.results.map((value): BankTransaction => {
    const transaction = record(value);
    if (id(transaction.accountId) !== accountId) return invalid();
    timestamp(transaction.date);
    const categoryId = typeof transaction.categoryId === 'string'
      && [8, 9].includes(transaction.categoryId.length)
      && !/[^0-9]/.test(transaction.categoryId) ? transaction.categoryId : undefined;
    const label = typeof transaction.category === 'string' && transaction.category.length <= 120
      ? transaction.category.trim() : '';
    const category = /^\p{L}[\p{L}\p{M}0-9 &'’.,/()–-]*$/u.test(label) ? label : undefined;
    const operationType = typeof transaction.operationType === 'string' && OPERATION_TYPES.has(transaction.operationType)
      ? transaction.operationType : undefined;
    const installments = transaction.type === 'DEBIT' ? installmentDetails(transaction.creditCardMetadata) : undefined;
    return {
      id: id(transaction.id), accountId, description: text(transaction.description, 1_024),
      amountMinor: Math.abs(amountMinor(transaction.amount)),
      direction: enumValue(transaction.type, ['DEBIT', 'CREDIT']),
      status: enumValue(transaction.status, ['PENDING', 'POSTED']),
      currency: currency(transaction.currencyCode ?? fallbackCurrency),
      occurredOn: civilDate((transaction.date as string).slice(0, 10)),
      updatedAt: timestamp(transaction.updatedAt),
      ...(categoryId ? { categoryId } : {}),
      ...(category ? { category } : {}),
      ...(operationType ? { operationType } : {}),
      ...(installments ? { installments } : {}),
    };
  });
  if (new Set(results.map(transaction => transaction.id)).size !== results.length) return invalid();
  return { results, nextAfter: nextAfter(page.next, accountId) };
}
