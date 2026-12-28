import type { Bandeira } from './bandeira'
import estilos from './CartaoVisual.module.css'

type Props = {
  nomeTitular: string
  bandeira: Bandeira
}

export function CartaoVisual({ nomeTitular, bandeira }: Props) {
  return (
    <div className={estilos.cartao} style={{ background: bandeira.plastico }}>
      <div className={estilos.topo}>
        <span className={estilos.chip} />
        <span className={estilos.bandeira}>{bandeira.nome}</span>
      </div>

      <p className={estilos.numero}>•••• •••• •••• ••••</p>

      <div className={estilos.rodape}>
        <div>
          <span className={estilos.rotulo}>Titular</span>
          <span className={estilos.valor}>{nomeTitular || 'NOME DO TITULAR'}</span>
        </div>
      </div>
    </div>
  )
}
