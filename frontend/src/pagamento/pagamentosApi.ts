import { chamarApi, ErroApi } from '../compartilhado/https'

export type FormaPagamento = 'CARTAO' | 'PIX'

export type DadosCartao = {
  token: string
  bandeira: string
  tipo: string
  parcelas: number
}

export type DadosPagamento =
  | { formaPagamento: 'CARTAO'; cartao: DadosCartao }
  | { formaPagamento: 'PIX'; cartao: null }

export type PagamentoEscolhido = {
  dados: DadosPagamento
  resumo: string
  total: number
}

export type StatusPagamento =
  | 'PENDENTE'
  | 'AGUARDANDO_PAGAMENTO'
  | 'APROVADO'
  | 'RECUSADO'
  | 'EXPIRADO'
  | 'ESTORNO_PENDENTE'
  | 'ESTORNADO'

export type Pagamento = {
  pedidoId: string
  transacaoId: string
  forma: FormaPagamento | null
  status: StatusPagamento
  valorTotal: number
  parcelas: number | null
  valorParcela: number | null
  valorPago: number | null
  pixCopiaECola: string | null
  pixQrBase64: string | null
  pixLink: string | null
  expiraEm: string | null
}

export const NOME_DA_FORMA: Record<FormaPagamento, string> = {
  CARTAO: 'Cartão',
  PIX: 'Pix',
}

export async function buscarPagamento(pedidoId: string): Promise<Pagamento | null> {
  try {
    return await chamarApi<Pagamento>('GET', `/api/pagamentos/pedidos/${encodeURIComponent(pedidoId)}`)
  } catch (falha) {
    if (falha instanceof ErroApi && falha.status === 404) return null
    throw falha
  }
}
