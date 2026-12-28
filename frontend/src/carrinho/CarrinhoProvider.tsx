import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { CarrinhoContexto, QUANTIDADE_MAXIMA_POR_LIVRO, type ItemCarrinho } from './carrinhoContexto'

const CHAVE = 'livraria.carrinho'

function salvarCarrinho(itens: ItemCarrinho[]): boolean {
  try {
    localStorage.setItem(CHAVE, JSON.stringify(itens))
    return true
  } catch {
    return false
  }
}

function lerCarrinhoSalvo(): ItemCarrinho[] {
  try {
    const salvo = localStorage.getItem(CHAVE)
    return salvo ? (JSON.parse(salvo) as ItemCarrinho[]) : []
  } catch {
    return []
  }
}

export function CarrinhoProvider({ children }: { children: ReactNode }) {
  const [itens, setItens] = useState<ItemCarrinho[]>(lerCarrinhoSalvo)

  useEffect(() => {
    salvarCarrinho(itens)
  }, [itens])

  function adicionar(item: Omit<ItemCarrinho, 'quantidade'>, quantidade: number) {
    setItens((atuais) => {
      const existente = atuais.find((atual) => atual.codigo === item.codigo)
      if (existente) {
        const nova = Math.min(existente.quantidade + quantidade, QUANTIDADE_MAXIMA_POR_LIVRO)
        return atuais.map((atual) => (atual.codigo === item.codigo ? { ...atual, quantidade: nova } : atual))
      }
      return [...atuais, { ...item, quantidade }]
    })
  }

  function alterarQuantidade(codigo: string, quantidade: number) {
    setItens((atuais) => atuais.map((item) => (item.codigo === codigo ? { ...item, quantidade } : item)))
  }

  function remover(codigo: string) {
    setItens((atuais) => atuais.filter((item) => item.codigo !== codigo))
  }

  const esvaziar = useCallback(() => setItens([]), [])

  const quantidadeTotal = itens.reduce((total, item) => total + item.quantidade, 0)
  const subtotal = itens.reduce((total, item) => total + item.preco * item.quantidade, 0)

  return (
    <CarrinhoContexto.Provider
      value={{ itens, quantidadeTotal, subtotal, adicionar, alterarQuantidade, remover, esvaziar }}
    >
      {children}
    </CarrinhoContexto.Provider>
  )
}
