import { chamarApi } from '../compartilhado/https'
import type { DadosPagamento, FormaPagamento } from '../pagamento/pagamentosApi'

export type StatusPedido = 'PROCESSANDO' | 'CONCLUIDO' | 'PAGAMENTO_RECUSADO' | 'FALHOU' | 'DEVOLVENDO' | 'DEVOLVIDO'

export type EnderecoDoPedido = {
  cep: string
  rua: string | null
  numero: string
  complemento: string | null
  bairro: string | null
  cidade: string
  estado: string
}

export type ItemDoPedido = {
  livro: { codigo: string; valorUnitario: number }
  quantidade: number
}

export type Tentativa = {
  transacaoId: string
  forma: FormaPagamento | null
  resultado: StatusPedido
  motivo: string | null
  finalizadoEm: string
}

export type Pedido = {
  id: string
  status: StatusPedido
  motivo: string | null
  itens: ItemDoPedido[]
  transacaoId: string
  criadoEm: string
  tentativas: Tentativa[]
  enderecoEntrega: EnderecoDoPedido | null
}

export function criarPedido(
  itens: ItemDoPedido[],
  pagamento: DadosPagamento,
  enderecoEntrega: EnderecoDoPedido,
): Promise<Pedido> {
  return chamarApi<Pedido>('POST', '/api/pedidos', { itens, ...pagamento, enderecoEntrega })
}

export function buscarPedido(id: string): Promise<Pedido> {
  return chamarApi<Pedido>('GET', `/api/pedidos/${encodeURIComponent(id)}`)
}

export function devolverPedido(id: string): Promise<Pedido> {
  return chamarApi<Pedido>('POST', `/api/pedidos/${encodeURIComponent(id)}/devolucao`)
}

export function tentarDeNovo(id: string, pagamento: DadosPagamento): Promise<Pedido> {
  return chamarApi<Pedido>('POST', `/api/pedidos/${encodeURIComponent(id)}/tentativas`, pagamento)
}
