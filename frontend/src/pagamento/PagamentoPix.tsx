import { useState } from 'react'
import { moeda } from '../compartilhado/moeda'
import { useTempoRestante } from './useTempoRestante'
import estilos from './PagamentoPix.module.css'

type Props = {
  copiaECola: string
  qrBase64: string | null
  valor: number
  expiraEm: string
}

const ULTIMO_MINUTO = 60

function minutosESegundos(total: number): string {
  return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, '0')}`
}

export function PagamentoPix({ copiaECola, qrBase64, valor, expiraEm }: Props) {
  const [aviso, setAviso] = useState('')
  const segundos = useTempoRestante(expiraEm)

  async function copiar() {
    try {
      await navigator.clipboard.writeText(copiaECola)
      setAviso('Código copiado.')
    } catch {
      setAviso('Não foi possível copiar. Selecione o código e copie.')
    }
  }

  if (segundos === 0) {
    return (
      <div className={estilos.pix}>
        <p className={estilos.texto} role="status">
          O tempo para pagar terminou. Estamos conferindo se o pagamento chegou...
        </p>
      </div>
    )
  }

  return (
    <div className={estilos.pix}>
      {qrBase64 && <img className={estilos.qr} src={`data:image/png;base64,${qrBase64}`} alt="QR Code do Pix" />}

      <div className={estilos.contagem} role="timer">
        <span className={estilos.texto}>O código expira em</span>
        <strong className={`${estilos.tempo} ${segundos <= ULTIMO_MINUTO ? estilos.acabando : ''}`}>
          {minutosESegundos(segundos)}
        </strong>
      </div>

      <p className={estilos.texto}>
        Pague <strong>{moeda(valor)}</strong> no aplicativo do seu banco. Leia o QR Code ou use o copia e cola.
      </p>
      <input
        className={estilos.codigo}
        readOnly
        value={copiaECola}
        aria-label="Código Pix copia e cola"
        onFocus={(e) => e.target.select()}
      />
      <button type="button" className={estilos.botao} onClick={copiar}>
        Copiar código
      </button>
      <span className={estilos.texto} role="status">
        {aviso}
      </span>
    </div>
  )
}
