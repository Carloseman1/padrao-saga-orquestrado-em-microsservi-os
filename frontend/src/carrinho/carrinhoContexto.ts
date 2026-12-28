import { createContext } from 'react'

export type ItemCarrinho = {
  codigo: string
  titulo: string
  preco: number
  capaUrl: string | null
  quantidade: number
}

export type Carrinho = {
  itens: ItemCarrinho[]
  quantidadeTotal: number
  subtotal: number
  adicionar: (item: Omit<ItemCarrinho, 'quantidade'>, quantidade: number) => void
  alterarQuantidade: (codigo: string, quantidade: number) => void
  remover: (codigo: string) => void
  esvaziar: () => void
}

export const QUANTIDADE_MAXIMA_POR_LIVRO = 5

export const CarrinhoContexto = createContext<Carrinho | null>(null)
