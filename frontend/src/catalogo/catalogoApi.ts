import { chamarApi } from '../compartilhado/https'

export type Categoria = 'TECNOLOGIA' | 'LITERATURA_BRASILEIRA' | 'HISTORIA' | 'OUTROS'

export type Situacao = 'DISPONIVEL' | 'ULTIMAS_UNIDADES' | 'ESGOTADO'

export type Livro = {
  codigo: string
  titulo: string
  preco: number
  autor: string | null
  editora: string | null
  categoria: Categoria
  descricao: string | null
  capaUrl: string | null
}

export type Disponibilidade = {
  situacao: Situacao
  restantes: number | null
}

type DisponibilidadeDoEstoque = {
  codigoLivro: string
  situacao: Situacao
  restantes: number | null
}

export const NOMES_DAS_CATEGORIAS: Record<Categoria, string> = {
  TECNOLOGIA: 'Tecnologia',
  LITERATURA_BRASILEIRA: 'Literatura brasileira',
  HISTORIA: 'História',
  OUTROS: 'Outros',
}

export const ORDEM_DAS_CATEGORIAS: Categoria[] = ['TECNOLOGIA', 'LITERATURA_BRASILEIRA', 'HISTORIA', 'OUTROS']

export function listarLivros(): Promise<Livro[]> {
  return chamarApi<Livro[]>('GET', '/api/livros')
}

export function buscarLivro(codigo: string): Promise<Livro> {
  return chamarApi<Livro>('GET', `/api/livros/${encodeURIComponent(codigo)}`)
}

export async function buscarDisponibilidade(): Promise<Map<string, Disponibilidade>> {
  const lista = await chamarApi<DisponibilidadeDoEstoque[]>('GET', '/api/estoques/disponibilidade')
  return new Map(lista.map((item) => [item.codigoLivro, { situacao: item.situacao, restantes: item.restantes }]))
}

export const QUANTIDADE_MAXIMA_POR_PEDIDO = 5

export function quantidadeMaxima(disponibilidade: Disponibilidade | undefined): number {
  if (!disponibilidade || disponibilidade.restantes === null) return QUANTIDADE_MAXIMA_POR_PEDIDO
  return Math.min(disponibilidade.restantes, QUANTIDADE_MAXIMA_POR_PEDIDO)
}

export function textoDasUltimasUnidades(restantes: number): string {
  return restantes === 1 ? 'Só resta 1 unidade' : `Últimas ${restantes} unidades`
}
