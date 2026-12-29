import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { CapaLivro } from '../catalogo/CapaLivro'
import { useCatalogo } from '../catalogo/useCatalogo'
import { useSessao } from '../usuario/useSessao'
import { EtapasDaSaga } from './EtapasDaSaga'
import { ehDevolucao, listarSagas, type EventoDaSaga } from './eventosApi'
import estilos from './MeusPedidos.module.css'

const moeda = (valor: number) => valor.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })
const data = (valor: string) =>
  new Date(valor).toLocaleString('pt-BR', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' })

type PedidoComSagas = { pedidoId: string; sagas: EventoDaSaga[] }

function agruparPorPedido(eventos: EventoDaSaga[]): PedidoComSagas[] {
  const grupos = new Map<string, EventoDaSaga[]>()
  for (const evento of eventos) {
    grupos.set(evento.pedidoId, [...(grupos.get(evento.pedidoId) ?? []), evento])
  }
  return [...grupos.entries()].map(([pedidoId, sagas]) => ({ pedidoId, sagas }))
}

function situacao(saga: EventoDaSaga): { texto: string; classe: string } {
  if (ehDevolucao(saga)) {
    return saga.status === 'FALHA'
      ? { texto: 'Devolvido', classe: estilos.concluido }
      : { texto: 'Em devolução', classe: estilos.andamento }
  }
  const terminou = saga.historico?.some((etapa) => etapa.origem === 'ORQUESTRADOR' && etapa.mensagem.startsWith('Saga finalizada'))
  if (!terminou) return { texto: 'Em processamento', classe: estilos.andamento }
  return saga.status === 'SUCESSO'
    ? { texto: 'Concluído', classe: estilos.concluido }
    : { texto: 'Não concluído', classe: estilos.falhou }
}

function tituloDaSaga(saga: EventoDaSaga, sagas: EventoDaSaga[]): string {
  const compras = sagas.filter((outra) => !ehDevolucao(outra))
  if (ehDevolucao(saga)) return compras.length > 0 ? 'Devolução' : 'Compra e devolução'
  if (compras.length > 1) return `Tentativa ${compras.length - compras.indexOf(saga)} de ${compras.length}`
  return sagas.length > 1 ? 'Compra' : 'Etapas da saga'
}

export function MeusPedidos() {
  const { usuario, carregando, abrirLogin } = useSessao()
  const { livros } = useCatalogo()
  const [pedidos, setPedidos] = useState<PedidoComSagas[] | null>(null)
  const [erro, setErro] = useState('')
  const [abertos, setAbertos] = useState<Set<string>>(new Set())

  useEffect(() => {
    if (!usuario) return
    listarSagas()
      .then((eventos) => setPedidos(agruparPorPedido(eventos)))
      .catch(() => setErro('Não foi possível carregar seus pedidos.'))
  }, [usuario])

  if (carregando) return <main className={estilos.pagina}>Carregando...</main>

  if (!usuario) {
    return (
      <main className={estilos.pagina}>
        <section className={estilos.cartao}>
          <h1 className={estilos.titulo}>Entre na sua conta para ver seus pedidos</h1>
          <button type="button" className={estilos.botao} onClick={abrirLogin}>
            Entrar
          </button>
        </section>
      </main>
    )
  }

  const livroPorCodigo = new Map(livros.map((livro) => [livro.codigo, livro]))

  function alternar(pedidoId: string) {
    setAbertos((atuais) => {
      const novos = new Set(atuais)
      if (novos.has(pedidoId)) novos.delete(pedidoId)
      else novos.add(pedidoId)
      return novos
    })
  }

  return (
    <main className={estilos.pagina}>
      <h1 className={estilos.titulo}>Meus pedidos</h1>
      <p className={estilos.subtitulo}>
        Cada pedido passa por uma saga: validação dos livros, estoque, pagamento e nota fiscal. Abra as etapas para ver o
        que cada serviço respondeu.
      </p>

      {erro && (
        <p className={estilos.erro} role="alert">
          {erro}
        </p>
      )}
      {pedidos && pedidos.length === 0 && <p className={estilos.subtitulo}>Você ainda não fez nenhum pedido.</p>}

      {pedidos?.map(({ pedidoId, sagas }) => {
        const atual = sagas[0]
        const itens = atual.pedido?.itens ?? []
        const total = itens.reduce((soma, item) => soma + item.livro.valorUnitario * item.quantidade, 0)
        const estado = situacao(atual)
        const aberto = abertos.has(pedidoId)

        return (
          <article key={pedidoId} className={estilos.cartao}>
            <header className={estilos.topo}>
              <div>
                <span className={estilos.rotulo}>Pedido realizado</span>
                <strong>{data(sagas[sagas.length - 1].criadoEm)}</strong>
              </div>
              <div>
                <span className={estilos.rotulo}>Total</span>
                <strong>{moeda(total)}</strong>
              </div>
              <div>
                <span className={estilos.rotulo}>Pedido nº</span>
                <strong title={pedidoId}>{pedidoId.slice(-8).toUpperCase()}</strong>
              </div>
              <span className={`${estilos.situacao} ${estado.classe}`}>{estado.texto}</span>
            </header>

            <div className={estilos.corpo}>
              <ul className={estilos.itens}>
                {itens.map((item) => {
                  const livro = livroPorCodigo.get(item.livro.codigo)
                  return (
                    <li key={item.livro.codigo}>
                      <span className={estilos.capa}>
                        <CapaLivro titulo={livro?.titulo ?? item.livro.codigo} capaUrl={livro?.capaUrl ?? null} />
                      </span>
                      <span>
                        {livro?.titulo ?? item.livro.codigo}
                        <small>Quantidade: {item.quantidade}</small>
                      </span>
                    </li>
                  )
                })}
              </ul>

              <div className={estilos.acoes}>
                <Link to={`/pedidos/${pedidoId}`} className={estilos.botao}>
                  Acompanhar pedido
                </Link>
                <button type="button" className={estilos.botaoSecundario} onClick={() => alternar(pedidoId)}>
                  {aberto ? 'Esconder etapas da saga' : 'Ver etapas da saga'}
                </button>
              </div>
            </div>

            {aberto &&
              sagas.map((saga) => (
                <section key={saga.id} className={estilos.saga}>
                  <h2 className={estilos.tituloSaga}>
                    {tituloDaSaga(saga, sagas)}
                    <small>Transação {saga.transacaoId}</small>
                  </h2>
                  <EtapasDaSaga etapas={saga.historico ?? []} />
                </section>
              ))}
          </article>
        )
      })}
    </main>
  )
}
