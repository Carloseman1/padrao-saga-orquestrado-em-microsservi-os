import { useState } from 'react'
import { Navigate } from 'react-router-dom'
import { useCarrinho } from '../carrinho/useCarrinho'
import { useSessao } from '../usuario/useSessao'
import { cepFormatado } from '../compartilhado/cep'
import { moeda } from '../compartilhado/moeda'
import type { PagamentoEscolhido } from '../pagamento/pagamentosApi'
import type { EnderecoEntrega } from './enderecosApi'
import { EtapaEndereco } from './EtapaEndereco'
import { EtapaPagamento } from './EtapaPagamento'
import { EtapaRevisao } from './EtapaRevisao'
import estilos from './Checkout.module.css'

type Etapa = 'endereco' | 'pagamento' | 'revisao'

const ETAPAS: { chave: Etapa; titulo: string }[] = [
  { chave: 'endereco', titulo: 'Endereço de entrega' },
  { chave: 'pagamento', titulo: 'Forma de pagamento' },
  { chave: 'revisao', titulo: 'Revisar e confirmar' },
]

export function FinalizarCompra() {
  const { usuario, carregando, abrirLogin } = useSessao()
  const { itens, quantidadeTotal, subtotal } = useCarrinho()
  const [etapa, setEtapa] = useState<Etapa>('endereco')
  const [endereco, setEndereco] = useState<EnderecoEntrega | null>(null)
  const [pagamento, setPagamento] = useState<PagamentoEscolhido | null>(null)

  if (itens.length === 0) {
    return <Navigate to="/carrinho" replace />
  }

  if (carregando) {
    return <main className={estilos.pagina}>Carregando...</main>
  }

  if (!usuario) {
    return (
      <main className={estilos.pagina}>
        <section className={estilos.etapas}>
          <h1 className={estilos.titulo}>Entre na sua conta para fechar o pedido</h1>
          <button type="button" className={estilos.botaoPrincipal} onClick={abrirLogin}>
            Entrar
          </button>
        </section>
      </main>
    )
  }

  const total = pagamento?.total ?? subtotal
  const juros = total - subtotal
  const indiceAtual = ETAPAS.findIndex((e) => e.chave === etapa)

  return (
    <main className={estilos.pagina}>
      <section className={estilos.etapas}>
        <h1 className={estilos.titulo}>Fechar pedido</h1>

        {ETAPAS.map((item, indice) => {
          const concluida = indice < indiceAtual
          const atual = indice === indiceAtual

          return (
            <section key={item.chave} className={`${estilos.etapa} ${atual ? estilos.etapaAtual : ''}`}>
              <header className={estilos.etapaTopo}>
                <span className={`${estilos.numero} ${concluida ? estilos.numeroConcluido : ''}`}>
                  {concluida ? '✓' : indice + 1}
                </span>
                <h2 className={estilos.etapaTitulo}>{item.titulo}</h2>
                {concluida && item.chave === 'endereco' && endereco && (
                  <span className={estilos.etapaResumo}>
                    {endereco.rua ?? 'Endereço'}, {endereco.numero} · {endereco.cidade}/{endereco.estado} · CEP{' '}
                    {cepFormatado(endereco.cep)}
                  </span>
                )}
                {concluida && item.chave === 'pagamento' && pagamento && (
                  <span className={estilos.etapaResumo}>{pagamento.resumo}</span>
                )}
                {concluida && (
                  <button type="button" className={estilos.link} onClick={() => setEtapa(item.chave)}>
                    Alterar
                  </button>
                )}
              </header>

              {atual && item.chave === 'endereco' && (
                <EtapaEndereco
                  selecionado={endereco}
                  aoSelecionar={setEndereco}
                  aoContinuar={() => setEtapa(pagamento ? 'revisao' : 'pagamento')}
                />
              )}

              {atual && item.chave === 'pagamento' && (
                <EtapaPagamento
                  valor={subtotal}
                  aoEscolher={(escolhido) => {
                    setPagamento(escolhido)
                    setEtapa('revisao')
                  }}
                />
              )}

              {atual && item.chave === 'revisao' && endereco && pagamento && (
                <EtapaRevisao endereco={endereco} pagamento={pagamento} />
              )}
            </section>
          )
        })}
      </section>

      <aside className={estilos.resumo} aria-label="Resumo do pedido">
        <h2 className={estilos.subtitulo}>Resumo do pedido</h2>
        <dl className={estilos.valores}>
          <dt>
            Itens ({quantidadeTotal}):
          </dt>
          <dd>{moeda(subtotal)}</dd>
          <dt>Frete:</dt>
          <dd className={estilos.gratis}>Grátis</dd>
          {juros >= 0.01 && (
            <>
              <dt>Juros do parcelamento:</dt>
              <dd>{moeda(juros)}</dd>
            </>
          )}
        </dl>
        <p className={estilos.total}>
          <span>Total do pedido:</span>
          <strong>{moeda(total)}</strong>
        </p>
      </aside>
    </main>
  )
}
