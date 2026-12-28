import { EscolhaPagamento } from '../pagamento/EscolhaPagamento'
import type { PagamentoEscolhido } from '../pagamento/pagamentosApi'
import estilos from './Checkout.module.css'

type Props = {
  valor: number
  aoEscolher: (pagamento: PagamentoEscolhido) => void
}

export function EtapaPagamento({ valor, aoEscolher }: Props) {
  return (
    <div className={estilos.etapaConteudo}>
      <EscolhaPagamento valor={valor} textoDoBotao="Usar esta forma de pagamento" aoEscolher={aoEscolher} />
    </div>
  )
}
