import { useCallback, useEffect, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router-dom'
import { useCarrinho } from '../carrinho/useCarrinho'
import { CapaLivro } from '../catalogo/CapaLivro'
import { useCatalogo } from '../catalogo/useCatalogo'
import { cepFormatado } from '../compartilhado/cep'
import { ErroApi } from '../compartilhado/https'
import { moeda } from '../compartilhado/moeda'
import { EscolhaPagamento } from '../pagamento/EscolhaPagamento'
import { PagamentoPix } from '../pagamento/PagamentoPix'
import { buscarPagamento, NOME_DA_FORMA, type Pagamento, type PagamentoEscolhido } from '../pagamento/pagamentosApi'
import { EtapasDaSaga } from './EtapasDaSaga'
import { sagaDoPedido, type EventoDaSaga } from './eventosApi'
import { buscarPedido, devolverPedido, tentarDeNovo, type Pedido } from './pedidosApi'
import estilos from './AcompanhamentoPedido.module.css'

const INTERVALO_DE_CONSULTA_MS = 2000
const INTERVALO_AGUARDANDO_PAGAMENTO_MS = 5000

type SituacaoEtapa = 'feita' | 'andamento' | 'falhou' | 'futura'

function etapasDo(pedido: Pedido, pagamento: Pagamento | null): { titulo: string; situacao: SituacaoEtapa }[] {
  if (pedido.status === 'DEVOLVENDO' || pedido.status === 'DEVOLVIDO') {
    return [
      { titulo: 'Pedido entregue', situacao: 'feita' },
      { titulo: 'Devolução solicitada', situacao: 'feita' },
      { titulo: 'Valor estornado', situacao: pagamento?.status === 'ESTORNADO' ? 'feita' : 'andamento' },
      { titulo: 'Devolução concluída', situacao: pedido.status === 'DEVOLVIDO' ? 'feita' : 'futura' },
    ]
  }

  const falhaNaNota = pedido.status === 'FALHOU' && (pedido.motivo ?? '').includes('NF-e')

  const cobranca: SituacaoEtapa =
    pedido.status === 'CONCLUIDO' || falhaNaNota
      ? 'feita'
      : pedido.status === 'PROCESSANDO'
        ? 'andamento'
        : 'falhou'

  const nota: SituacaoEtapa =
    pedido.status === 'CONCLUIDO' ? 'feita' : falhaNaNota ? 'falhou' : pedido.status === 'PROCESSANDO' ? 'futura' : 'futura'

  const entrega: SituacaoEtapa = pedido.status === 'CONCLUIDO' ? 'feita' : 'futura'

  return [
    { titulo: 'Pedido realizado', situacao: 'feita' },
    { titulo: 'Pagamento confirmado', situacao: cobranca },
    { titulo: 'Nota fiscal emitida', situacao: nota },
    { titulo: 'Em separação', situacao: entrega },
    { titulo: 'Enviado', situacao: entrega },
    { titulo: 'Entregue', situacao: entrega },
  ]
}

function comStatusDaSaga(pedido: Pedido, saga: EventoDaSaga): Pedido {
  const falha = saga.historico?.find((etapa) => etapa.status === 'ROLLBACK_PENDENTE')
  return {
    ...pedido,
    status: saga.status === 'SUCESSO' ? 'CONCLUIDO' : 'FALHOU',
    motivo: falha?.mensagem ?? null,
    tentativas: pedido.tentativas ?? [],
  }
}

const TITULOS: Record<Pedido['status'], string> = {
  PROCESSANDO: 'Estamos processando o seu pedido',
  CONCLUIDO: 'Pedido entregue!',
  PAGAMENTO_RECUSADO: 'O pagamento não foi aprovado',
  FALHOU: 'Não conseguimos concluir o seu pedido',
  DEVOLVENDO: 'Estamos processando a devolução',
  DEVOLVIDO: 'Pedido devolvido',
}

export function AcompanhamentoPedido() {
  const { id = '' } = useParams()
  const { livros } = useCatalogo()
  const { esvaziar } = useCarrinho()
  const pedidoNovo = (useLocation().state as { pedidoNovo?: boolean } | null)?.pedidoNovo === true
  const [carregado, setCarregado] = useState<Pedido | null>(null)
  const [saga, setSaga] = useState<EventoDaSaga | null>(null)
  const [ultimoPagamento, setUltimoPagamento] = useState<Pagamento | null>(null)
  const [verSaga, setVerSaga] = useState(false)
  const [erro, setErro] = useState('')

  const carregar = useCallback(() => {
    buscarPedido(id)
      .then(setCarregado)
      .catch((falha) => setErro(falha instanceof ErroApi ? falha.message : 'Não foi possível carregar o pedido.'))
  }, [id])

  useEffect(() => {
    carregar()
  }, [carregar])

  useEffect(() => {
    if (!carregado) return
    sagaDoPedido(carregado.id)
      .then(setSaga)
      .catch(() => setSaga(null))
  }, [carregado])

  useEffect(() => {
    if (!carregado) return
    let ativo = true
    buscarPagamento(carregado.id)
      .then((encontrado) => {
        if (ativo) setUltimoPagamento(encontrado)
      })
      .catch(() => undefined)
    return () => {
      ativo = false
    }
  }, [carregado])

  const pedido = carregado && !carregado.status && saga ? comStatusDaSaga(carregado, saga) : carregado
  const pagamento = ultimoPagamento && ultimoPagamento.transacaoId === pedido?.transacaoId ? ultimoPagamento : null
  const aguardandoPagamento = pedido?.status === 'PROCESSANDO' && pagamento?.status === 'AGUARDANDO_PAGAMENTO'
  const estornoPendente = pagamento?.status === 'ESTORNO_PENDENTE'
  const emAndamento = pedido?.status === 'PROCESSANDO' || pedido?.status === 'DEVOLVENDO' || estornoPendente
  const codigoPix = aguardandoPagamento ? pagamento.pixCopiaECola : null

  useEffect(() => {
    if (pedidoNovo) esvaziar()
  }, [pedidoNovo, esvaziar])

  useEffect(() => {
    if (!emAndamento) return
    const intervalo = aguardandoPagamento || estornoPendente ? INTERVALO_AGUARDANDO_PAGAMENTO_MS : INTERVALO_DE_CONSULTA_MS
    const temporizador = window.setInterval(carregar, intervalo)
    return () => window.clearInterval(temporizador)
  }, [emAndamento, aguardandoPagamento, estornoPendente, carregar])

  if (erro && !carregado) {
    return (
      <main className={estilos.pagina}>
        <p className={estilos.erro} role="alert">
          {erro}
        </p>
      </main>
    )
  }

  if (!pedido || !pedido.status) {
    return <main className={estilos.pagina}>Carregando o pedido...</main>
  }

  const total = pedido.itens.reduce((soma, item) => soma + item.livro.valorUnitario * item.quantidade, 0)
  const livroPorCodigo = new Map(livros.map((livro) => [livro.codigo, livro]))
  const etapas = etapasDo(pedido, pagamento)

  return (
    <main className={estilos.pagina}>
      <section className={`${estilos.cartao} ${estilos[pedido.status.toLowerCase()]}`}>
        <p className={estilos.numeroPedido}>Pedido nº {pedido.id.slice(-8).toUpperCase()}</p>
        <h1 className={estilos.titulo}>{codigoPix ? 'Falta só pagar o Pix' : TITULOS[pedido.status]}</h1>
        {pedido.status === 'PROCESSANDO' && (
          <p className={estilos.subtitulo}>
            {codigoPix
              ? 'Assim que o pagamento for confirmado, a página atualiza sozinha.'
              : aguardandoPagamento
                ? 'O pagamento está em análise. A página atualiza sozinha.'
                : 'Isso leva só alguns segundos. A página atualiza sozinha.'}
          </p>
        )}
        {codigoPix && pagamento?.expiraEm && (
          <PagamentoPix
            copiaECola={codigoPix}
            qrBase64={pagamento.pixQrBase64}
            valor={pagamento.valorTotal}
            expiraEm={pagamento.expiraEm}
          />
        )}
        {pedido.status === 'CONCLUIDO' && (
          <p className={estilos.subtitulo}>Pagamento aprovado, nota fiscal emitida e livros recebidos por você.</p>
        )}
        {pedido.status === 'DEVOLVENDO' && (
          <p className={estilos.subtitulo}>Vamos cancelar a nota fiscal e estornar o pagamento. A página atualiza sozinha.</p>
        )}
        {pedido.status === 'DEVOLVIDO' && (
          <p className={estilos.subtitulo}>
            {estornoPendente
              ? 'A devolução foi aceita e o estorno será concluído em breve.'
              : 'O pagamento foi estornado e os livros voltaram ao estoque.'}
          </p>
        )}
        {pedido.motivo && pedido.status !== 'CONCLUIDO' && <p className={estilos.motivo}>{pedido.motivo}</p>}
        {pedido.status === 'FALHOU' && (
          <p className={estilos.subtitulo}>
            {pagamento?.status === 'ESTORNO_PENDENTE'
              ? 'O estorno do pagamento foi solicitado e será concluído em breve.'
              : 'Se algum valor foi cobrado, ele já foi estornado.'}{' '}
            Os livros voltaram ao estoque.
          </p>
        )}

        <ol className={estilos.linhaDoTempo}>
          {etapas.map((etapa) => (
            <li key={etapa.titulo} className={estilos[etapa.situacao]}>
              <span className={estilos.marcador} aria-hidden="true">
                {etapa.situacao === 'feita' ? '✓' : etapa.situacao === 'falhou' ? '✕' : ''}
              </span>
              <span className={estilos.nomeEtapa}>{etapa.titulo}</span>
            </li>
          ))}
        </ol>

        {pedido.status === 'CONCLUIDO' && pagamento?.status === 'APROVADO' && (
          <Devolucao pedidoId={pedido.id} aoDevolver={setCarregado} />
        )}

        {saga && pedido.status !== 'PROCESSANDO' && (
          <button type="button" className={estilos.botaoSecundario} onClick={() => setVerSaga((atual) => !atual)}>
            {verSaga ? 'Esconder etapas da saga' : 'Ver etapas da saga'}
          </button>
        )}
        {verSaga && saga && <EtapasDaSaga etapas={saga.historico ?? []} />}
      </section>

      {pedido.status === 'PAGAMENTO_RECUSADO' && (
        <NovaTentativa
          pedidoId={pedido.id}
          valor={total}
          aoTentar={(atualizado) => {
            setCarregado(atualizado)
          }}
        />
      )}

      <div className={estilos.detalhes}>
        <section className={estilos.cartao}>
          <h2 className={estilos.tituloSecao}>Itens</h2>
          <ul className={estilos.itens}>
            {pedido.itens.map((item) => {
              const livro = livroPorCodigo.get(item.livro.codigo)
              return (
                <li key={item.livro.codigo}>
                  <span className={estilos.capa}>
                    <CapaLivro titulo={livro?.titulo ?? item.livro.codigo} capaUrl={livro?.capaUrl ?? null} />
                  </span>
                  <span className={estilos.nomeItem}>
                    {livro ? <Link to={`/livros/${livro.codigo}`}>{livro.titulo}</Link> : item.livro.codigo}
                    <small>Quantidade: {item.quantidade}</small>
                  </span>
                  <strong>{moeda(item.livro.valorUnitario * item.quantidade)}</strong>
                </li>
              )
            })}
          </ul>
          <p className={estilos.total}>
            Total: <strong>{moeda(total)}</strong>
          </p>
        </section>

        <section className={estilos.cartao}>
          <h2 className={estilos.tituloSecao}>Entrega</h2>
          {pedido.enderecoEntrega ? (
            <p className={estilos.texto}>
              {pedido.enderecoEntrega.rua ?? 'Endereço'}, {pedido.enderecoEntrega.numero}
              {pedido.enderecoEntrega.complemento ? ` - ${pedido.enderecoEntrega.complemento}` : ''}
              <br />
              {pedido.enderecoEntrega.bairro ? `${pedido.enderecoEntrega.bairro}, ` : ''}
              {pedido.enderecoEntrega.cidade}/{pedido.enderecoEntrega.estado} · CEP{' '}
              {cepFormatado(pedido.enderecoEntrega.cep)}
            </p>
          ) : (
            <p className={estilos.texto}>Endereço não informado.</p>
          )}

          {pagamento && <ResumoPagamento pagamento={pagamento} />}

          {pedido.tentativas.length > 0 && (
            <>
              <h2 className={estilos.tituloSecao}>Tentativas de pagamento</h2>
              <ul className={estilos.tentativas}>
                {pedido.tentativas.map((tentativa) => (
                  <li key={tentativa.transacaoId}>
                    <span className={tentativa.resultado === 'CONCLUIDO' ? estilos.aprovada : estilos.recusada}>
                      {tentativa.forma ? `${NOME_DA_FORMA[tentativa.forma]}: ` : ''}
                      {tentativa.resultado === 'CONCLUIDO' ? 'aprovada' : 'não aprovada'}
                    </span>
                    {tentativa.motivo && <small>{tentativa.motivo}</small>}
                  </li>
                ))}
              </ul>
            </>
          )}
        </section>
      </div>
    </main>
  )
}

function Devolucao({ pedidoId, aoDevolver }: { pedidoId: string; aoDevolver: (pedido: Pedido) => void }) {
  const [confirmando, setConfirmando] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState('')

  async function devolver() {
    setErro('')
    setEnviando(true)
    try {
      aoDevolver(await devolverPedido(pedidoId))
    } catch (falha) {
      setErro(falha instanceof ErroApi ? falha.message : 'Não foi possível pedir a devolução.')
      setEnviando(false)
    }
  }

  if (!confirmando) {
    return (
      <button type="button" className={estilos.botaoSecundario} onClick={() => setConfirmando(true)}>
        Devolver pedido
      </button>
    )
  }

  return (
    <>
      <p className={estilos.texto}>Devolver todos os livros e receber o valor de volta?</p>
      <div className={estilos.acoes}>
        <button type="button" className={estilos.botaoPrincipal} onClick={devolver} disabled={enviando}>
          {enviando ? 'Enviando...' : 'Confirmar devolução'}
        </button>
        <button type="button" className={estilos.botaoSecundario} onClick={() => setConfirmando(false)} disabled={enviando}>
          Cancelar
        </button>
      </div>
      {erro && (
        <p className={estilos.erro} role="alert">
          {erro}
        </p>
      )}
    </>
  )
}

function ResumoPagamento({ pagamento }: { pagamento: Pagamento }) {
  const parcelas = pagamento.parcelas ?? 1
  const parcelado = pagamento.forma === 'CARTAO' && pagamento.valorParcela !== null
  const totalPago = moeda(pagamento.valorPago ?? pagamento.valorTotal)

  return (
    <>
      <h2 className={estilos.tituloSecao}>Pagamento</h2>
      <p className={estilos.texto}>
        {pagamento.forma ? NOME_DA_FORMA[pagamento.forma] : 'Forma não informada'}
        {parcelado && ` · ${parcelas}x de ${moeda(pagamento.valorParcela ?? 0)}`}
        {pagamento.status === 'APROVADO' && (
          <>
            <br />
            Total pago: <strong>{totalPago}</strong>
          </>
        )}
        {pagamento.status === 'ESTORNADO' && (
          <>
            <br />
            Valor estornado: <strong>{totalPago}</strong>
          </>
        )}
        {pagamento.status === 'ESTORNO_PENDENTE' && (
          <>
            <br />
            Estorno de <strong>{totalPago}</strong> em andamento
          </>
        )}
      </p>
    </>
  )
}

type PropsDaTentativa = { pedidoId: string; valor: number; aoTentar: (pedido: Pedido) => void }

function NovaTentativa({ pedidoId, valor, aoTentar }: PropsDaTentativa) {
  const [erro, setErro] = useState('')

  async function tentar({ dados }: PagamentoEscolhido) {
    setErro('')
    try {
      aoTentar(await tentarDeNovo(pedidoId, dados))
    } catch (falha) {
      setErro(falha instanceof ErroApi ? falha.message : 'Não foi possível tentar de novo.')
    }
  }

  return (
    <section className={estilos.cartao}>
      <h2 className={estilos.tituloSecao}>Tente pagar de novo</h2>
      <p className={estilos.texto}>Use outro cartão ou troque a forma de pagamento.</p>

      <EscolhaPagamento valor={valor} textoDoBotao="Pagar" aoEscolher={tentar} />

      {erro && (
        <p className={estilos.erro} role="alert">
          {erro}
        </p>
      )}
    </section>
  )
}
