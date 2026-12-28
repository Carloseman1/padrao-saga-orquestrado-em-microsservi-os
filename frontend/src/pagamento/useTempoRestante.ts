import { useEffect, useState } from 'react'

function segundosAte(instante: string): number {
  return Math.max(0, Math.ceil((new Date(instante).getTime() - Date.now()) / 1000))
}

export function useTempoRestante(expiraEm: string): number {
  const [segundos, setSegundos] = useState(() => segundosAte(expiraEm))

  useEffect(() => {
    const atualizar = () => setSegundos(segundosAte(expiraEm))
    atualizar()
    const temporizador = window.setInterval(atualizar, 1000)
    return () => window.clearInterval(temporizador)
  }, [expiraEm])

  return segundos
}
