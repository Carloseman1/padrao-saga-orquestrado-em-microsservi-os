import { chamarApi } from '../compartilhado/https'
import type { EnderecoInformado } from '../usuario/usuarioApi'

export const LIMITE_DE_ENDERECOS = 2

export type EnderecoEntrega = {
  id: number
  cep: string
  rua: string | null
  numero: string
  complemento: string | null
  bairro: string | null
  cidade: string
  estado: string
}

export type DadosEndereco = {
  cep: string
  numero: string
  complemento: string
  enderecoInformado: EnderecoInformado | null
}

const CAMINHO = '/api/usuarios/me/enderecos'

export function listarEnderecos(): Promise<EnderecoEntrega[]> {
  return chamarApi<EnderecoEntrega[]>('GET', CAMINHO)
}

export function adicionarEndereco(dados: DadosEndereco): Promise<EnderecoEntrega> {
  return chamarApi<EnderecoEntrega>('POST', CAMINHO, dados)
}

export function alterarEndereco(id: number, dados: DadosEndereco): Promise<EnderecoEntrega> {
  return chamarApi<EnderecoEntrega>('PUT', `${CAMINHO}/${id}`, dados)
}

export function removerEndereco(id: number): Promise<void> {
  return chamarApi<void>('DELETE', `${CAMINHO}/${id}`)
}

