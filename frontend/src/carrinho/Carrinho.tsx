import { Link, useNavigate } from 'react-router-dom'
import { CapaLivro } from '../catalogo/CapaLivro'
import { Preco } from '../catalogo/Preco'
import { useSessao } from '../usuario/useSessao'
import { quantidadeMaxima, textoDasUltimasUnidades } from '../catalogo/catalogoApi'
import { useCatalogo } from '../catalogo/useCatalogo'
import { useCarrinho } from './useCarrinho'
import estilos from './Carrinho.module.css'

export function Carrinho() {
  const { itens, quantidadeTotal, subtotal, alterarQuantidade, remover } = useCarrinho()
  const { usuario, abrirLogin } = useSessao()
  const { disponibilidade } = useCatalogo()
  const navegar = useNavigate()
  const problemaDeEstoque = itens.some((item) => {
    const estoque = disponibilidade.get(item.codigo)
    return estoque?.situacao === 'ESGOTADO' || item.quantidade > quantidadeMaxima(estoque)
  })

  function finalizar() {
    if (problemaDeEstoque) return
    if (!usuario) {
      abrirLogin()
      return
    }
    navegar('/finalizar-compra')
  }

  if (itens.length === 0) {
    return (
      <main className={estilos.pagina}>
        <section className={`${estilos.lista} ${estilos.vazio}`}>
          <h1 className={estilos.titulo}>Seu carrinho está vazio</h1>
          <p>Que tal dar uma olhada nos destaques de hoje?</p>
          <Link to="/" className={estilos.botao}>
            Ver livros
          </Link>
        </section>
      </main>
    )
  }

  const textoItens = `${quantidadeTotal} ${quantidadeTotal === 1 ? 'item' : 'itens'}`

  return (
    <main className={estilos.pagina}>
      <section className={estilos.lista}>
        <header className={estilos.topo}>
          <h1 className={estilos.titulo}>Carrinho de compras</h1>
          <span className={estilos.legendaPreco}>Preço</span>
        </header>

        {itens.map((item) => {
          const estoque = disponibilidade.get(item.codigo)
          const maximo = quantidadeMaxima(estoque)
          const esgotado = estoque?.situacao === 'ESGOTADO'
          const excede = !esgotado && item.quantidade > maximo
          const opcoes = Math.max(maximo, item.quantidade, 1)

          return (
          <article key={item.codigo} className={estilos.item}>
            <Link to={`/livros/${item.codigo}`} className={estilos.capa}>
              <CapaLivro titulo={item.titulo} capaUrl={item.capaUrl} />
            </Link>

            <div className={estilos.info}>
              <Link to={`/livros/${item.codigo}`} className={estilos.nome}>
                {item.titulo}
              </Link>
              {esgotado ? (
                <span className={estilos.semEstoque}>Esgotado. Exclua do carrinho para continuar.</span>
              ) : estoque?.situacao === 'ULTIMAS_UNIDADES' && estoque.restantes ? (
                <span className={estilos.ultimas}>{textoDasUltimasUnidades(estoque.restantes)} em estoque</span>
              ) : (
                <span className={estilos.estoque}>Em estoque</span>
              )}
              {excede && (
                <span className={estilos.semEstoque}>
                  A quantidade escolhida é maior que o estoque. Escolha até {maximo}.
                </span>
              )}
              <span className={estilos.frete}>Frete grátis</span>

              <div className={estilos.acoes}>
                <label className={estilos.quantidade}>
                  Qtd:
                  <select
                    value={item.quantidade}
                    onChange={(e) => alterarQuantidade(item.codigo, Number(e.target.value))}
                    disabled={esgotado}
                  >
                    {Array.from({ length: opcoes }, (_, i) => i + 1).map((n) => (
                      <option key={n} value={n} disabled={n > maximo}>
                        {n}
                      </option>
                    ))}
                  </select>
                </label>
                <span className={estilos.separador} aria-hidden="true">
                  |
                </span>
                <button type="button" className={estilos.link} onClick={() => remover(item.codigo)}>
                  Excluir
                </button>
              </div>
            </div>

            <div className={estilos.preco}>
              <Preco valor={item.preco * item.quantidade} />
            </div>
          </article>
          )
        })}

        <p className={estilos.subtotalLista}>
          Subtotal ({textoItens}): <strong>{subtotal.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })}</strong>
        </p>
      </section>

      <aside className={estilos.resumo}>
        <p className={estilos.freteResumo}>✓ Seu pedido tem frete grátis</p>
        <p className={estilos.subtotal}>
          Subtotal ({textoItens}):{' '}
          <strong>{subtotal.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })}</strong>
        </p>
        <button type="button" className={estilos.botao} onClick={finalizar} disabled={problemaDeEstoque}>
          Fechar pedido
        </button>
        {problemaDeEstoque && (
          <p className={estilos.alertaEstoque}>Ajuste os itens sem estoque suficiente para fechar o pedido.</p>
        )}
        {!usuario && <p className={estilos.dica}>Você vai entrar na sua conta antes de escolher o endereço.</p>}
      </aside>
    </main>
  )
}
