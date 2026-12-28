import { useState } from 'react'
import { moeda } from '../compartilhado/moeda'
import { FormularioCartao } from './FormularioCartao'
import type { FormaPagamento, PagamentoEscolhido } from './pagamentosApi'
import estilos from './EscolhaPagamento.module.css'

type Props = {
  valor: number
  textoDoBotao: string
  aoEscolher: (pagamento: PagamentoEscolhido) => void | Promise<void>
}

const FORMAS: { forma: FormaPagamento; titulo: string; descricao: string }[] = [
  { forma: 'CARTAO', titulo: 'Cartão', descricao: 'À vista ou parcelado' },
  { forma: 'PIX', titulo: 'Pix', descricao: 'QR Code ou copia e cola, com aprovação na hora' },
]

export function EscolhaPagamento({ valor, textoDoBotao, aoEscolher }: Props) {
  const [forma, setForma] = useState<FormaPagamento>('CARTAO')
  const [enviando, setEnviando] = useState(false)

  async function escolherPix() {
    setEnviando(true)
    try {
      await aoEscolher({ dados: { formaPagamento: 'PIX', cartao: null }, resumo: 'Pix à vista', total: valor })
    } finally {
      setEnviando(false)
    }
  }

  return (
    <div className={estilos.escolha}>
      <div className={estilos.formas} role="radiogroup" aria-label="Forma de pagamento">
        {FORMAS.map((opcao) => (
          <label key={opcao.forma} className={`${estilos.forma} ${forma === opcao.forma ? estilos.formaAtiva : ''}`}>
            <input
              type="radio"
              name="formaPagamento"
              checked={forma === opcao.forma}
              onChange={() => setForma(opcao.forma)}
            />
            <span>
              <strong>{opcao.titulo}</strong>
              <small>{opcao.descricao}</small>
            </span>
          </label>
        ))}
      </div>

      {forma === 'CARTAO' ? (
        <FormularioCartao valor={valor} textoDoBotao={textoDoBotao} aoEscolher={aoEscolher} />
      ) : (
        <>
          <p className={estilos.texto}>
            Total de <strong>{moeda(valor)}</strong>. O código do Pix aparece na página do pedido, depois da confirmação.
          </p>
          <button type="button" className={estilos.botaoPrincipal} onClick={escolherPix} disabled={enviando}>
            {enviando ? 'Enviando...' : textoDoBotao}
          </button>
        </>
      )}
    </div>
  )
}
