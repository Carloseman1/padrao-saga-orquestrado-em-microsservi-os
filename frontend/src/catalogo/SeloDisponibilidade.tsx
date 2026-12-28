import { textoDasUltimasUnidades, type Disponibilidade } from './catalogoApi'
import estilos from './SeloDisponibilidade.module.css'


export function SeloDisponibilidade({ disponibilidade }: { disponibilidade: Disponibilidade | undefined }) {
  if (disponibilidade?.situacao === 'ESGOTADO') {
    return <span className={`${estilos.selo} ${estilos.esgotado}`}>Esgotado</span>
  }

  if (disponibilidade?.situacao === 'ULTIMAS_UNIDADES') {
    return (
      <span className={`${estilos.selo} ${estilos.ultimas}`}>
        {disponibilidade.restantes ? textoDasUltimasUnidades(disponibilidade.restantes) : 'Últimas unidades'}
      </span>
    )
  }

  return null
}
