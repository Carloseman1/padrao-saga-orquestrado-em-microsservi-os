import { chamarApi } from '../compartilhado/https'

export type StatusSaga = 'SUCESSO' | 'ROLLBACK_PENDENTE' | 'FALHA'

export type EtapaDaSaga = {
  origem: string
  status: StatusSaga
  mensagem: string
  criadoEm: string
}

export type EventoDaSaga = {
  id: string
  pedidoId: string
  transacaoId: string
  status: StatusSaga | null
  historico: EtapaDaSaga[] | null
  criadoEm: string
  pedido: {
    itens: { livro: { codigo: string; valorUnitario: number }; quantidade: number }[]
    valorTotal: number
  }
}

export function listarSagas(): Promise<EventoDaSaga[]> {
  return chamarApi<EventoDaSaga[]>('GET', '/api/eventos/todos')
}

export function sagaDoPedido(pedidoId: string): Promise<EventoDaSaga> {
  return chamarApi<EventoDaSaga>('GET', `/api/eventos?pedidoId=${encodeURIComponent(pedidoId)}`)
}
