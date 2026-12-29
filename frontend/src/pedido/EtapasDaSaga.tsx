import type { EtapaDaSaga, StatusSaga } from './eventosApi'
import estilos from './EtapasDaSaga.module.css'

const SERVICOS: Record<string, string> = {
  PEDIDO_SERVICE: 'Pedido',
  ORQUESTRADOR: 'Orquestrador',
  VALIDACAO_LIVRO_SERVICE: 'Validação dos livros',
  ESTOQUE_SERVICE: 'Estoque',
  PAGAMENTO_SERVICE: 'Pagamento',
  FISCAL_SERVICE: 'Nota fiscal',
}

const STATUS: Record<StatusSaga, { texto: string; classe: string }> = {
  SUCESSO: { texto: 'Sucesso', classe: estilos.sucesso },
  ROLLBACK_PENDENTE: { texto: 'Falhou, desfazendo', classe: estilos.falhou },
  FALHA: { texto: 'Desfeito', classe: estilos.desfeito },
}

function statusDaEtapa(etapa: EtapaDaSaga, naDevolucao: boolean) {
  if (!naDevolucao) return STATUS[etapa.status]
  if (etapa.origem === 'PEDIDO_SERVICE') return { texto: 'Solicitada', classe: estilos.sucesso }
  if (etapa.origem === 'ORQUESTRADOR') return { texto: 'Concluída', classe: estilos.sucesso }
  return { texto: 'Desfeito', classe: estilos.sucesso }
}

export function EtapasDaSaga({ etapas }: { etapas: EtapaDaSaga[] }) {
  if (etapas.length === 0) {
    return <p className={estilos.vazio}>A saga ainda não registrou etapas.</p>
  }

  const inicio = new Date(etapas[0].criadoEm).getTime()
  const indiceDaDevolucao = etapas.findIndex((etapa) => etapa.origem === 'PEDIDO_SERVICE')
  const indiceDaFalha = etapas.findIndex((etapa) => etapa.status === 'ROLLBACK_PENDENTE')

  return (
    <ol className={estilos.lista}>
      {etapas.map((etapa, indice) => {
        const naDevolucao = indiceDaDevolucao >= 0 && indice >= indiceDaDevolucao
        const status = statusDaEtapa(etapa, naDevolucao)
        const segundos = ((new Date(etapa.criadoEm).getTime() - inicio) / 1000).toFixed(2)

        return (
          <li key={`${etapa.criadoEm}-${indice}`} className={estilos.etapa}>
            {indice === indiceDaFalha && <span className={estilos.divisor}>{naDevolucao ? 'Início da devolução' : 'Início da compensação'}</span>}
            <span className={estilos.tempo}>+{segundos}s</span>
            <span className={estilos.servico}>{SERVICOS[etapa.origem] ?? etapa.origem}</span>
            <span className={`${estilos.status} ${status.classe}`}>{status.texto}</span>
            <span className={estilos.mensagem}>{etapa.mensagem}</span>
          </li>
        )
      })}
    </ol>
  )
}
