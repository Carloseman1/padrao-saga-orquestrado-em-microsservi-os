import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useCarrinho } from '../carrinho/useCarrinho'
import { CapaLivro } from '../catalogo/CapaLivro'
import { buscarDisponibilidade, quantidadeMaxima } from '../catalogo/catalogoApi'
import { cepFormatado } from '../compartilhado/cep'
import { ErroApi } from '../compartilhado/https'
import { moeda } from '../compartilhado/moeda'
import type { PagamentoEscolhido } from '../pagamento/pagamentosApi'
import { criarPedido } from '../pedido/pedidosApi'
import type { EnderecoEntrega } from './enderecosApi'
import estilos from './Checkout.module.css'

type Props = {
  endereco: EnderecoEntrega
  pagamento: PagamentoEscolhido
}

export function EtapaRevisao({ endereco, pagamento }: Props) {
  const { itens } = useCarrinho()
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState('')
  const navegar = useNavigate()

  async function itensSemEstoque(): Promise<string[]> {
    const estoque = await buscarDisponibilidade()
    return itens
      .filter((item) => {
        const disponivel = estoque.get(item.codigo)
        return disponivel?.situacao === 'ESGOTADO' || item.quantidade > quantidadeMaxima(disponivel)
      })
      .map((item) => {
        const restantes = estoque.get(item.codigo)?.restantes ?? 0
        return restantes > 0
          ? `${item.titulo}: só ${restantes === 1 ? 'resta 1 unidade' : `restam ${restantes} unidades`}`
          : `${item.titulo}: esgotado`
      })
  }

  async function confirmar() {
    setErro('')
    setEnviando(true)
    try {
      const semEstoque = await itensSemEstoque()
      if (semEstoque.length > 0) {
        setErro(`O estoque mudou e não cobre o seu pedido. ${semEstoque.join('. ')}. Ajuste o carrinho para continuar.`)
        setEnviando(false)
        return
      }

      const pedido = await criarPedido(
        itens.map((item) => ({ livro: { codigo: item.codigo, valorUnitario: item.preco }, quantidade: item.quantidade })),
        pagamento.dados,
        {
          cep: endereco.cep,
          rua: endereco.rua,
          numero: endereco.numero,
          complemento: endereco.complemento,
          bairro: endereco.bairro,
          cidade: endereco.cidade,
          estado: endereco.estado,
        },
      )
      navegar(`/pedidos/${pedido.id}`, { state: { pedidoNovo: true } })
    } catch (falha) {
      setErro(falha instanceof ErroApi ? falha.message : 'Não foi possível registrar o pedido. Tente de novo.')
      setEnviando(false)
    }
  }

  return (
    <div className={estilos.etapaConteudo}>
      <div className={estilos.revisao}>
        <div>
          <h3 className={estilos.subtitulo}>Entregar em</h3>
          <p className={estilos.textoRevisao}>
            {endereco.rua ?? 'Endereço'}, {endereco.numero}
            {endereco.complemento ? ` - ${endereco.complemento}` : ''}
            <br />
            {endereco.bairro ? `${endereco.bairro}, ` : ''}
            {endereco.cidade}/{endereco.estado} · CEP {cepFormatado(endereco.cep)}
          </p>
        </div>
        <div>
          <h3 className={estilos.subtitulo}>Pagar com</h3>
          <p className={estilos.textoRevisao}>
            {pagamento.resumo}
          </p>
        </div>
      </div>

      <ul className={estilos.itensRevisao}>
        {itens.map((item) => (
          <li key={item.codigo}>
            <span className={estilos.capaRevisao}>
              <CapaLivro titulo={item.titulo} capaUrl={item.capaUrl} />
            </span>
            <span className={estilos.nomeRevisao}>
              {item.titulo}
              <small>Quantidade: {item.quantidade}</small>
            </span>
            <strong>{moeda(item.preco * item.quantidade)}</strong>
          </li>
        ))}
      </ul>

      {erro && (
        <p className={estilos.erro} role="alert">
          {erro}
        </p>
      )}

      <div className={estilos.confirmacao}>
        <button type="button" className={estilos.botaoPrincipal} onClick={confirmar} disabled={enviando}>
          {enviando ? 'Enviando o pedido...' : 'Confirmar pedido'}
        </button>
        <span className={estilos.totalConfirmacao}>
          Total do pedido: <strong>{moeda(pagamento.total)}</strong>
        </span>
      </div>
      <p className={estilos.dica}>
        Ao confirmar, o pedido passa pela validação, pelo estoque, pelo pagamento e pela emissão da nota fiscal. Você
        acompanha cada etapa na próxima tela.
      </p>
    </div>
  )
}
