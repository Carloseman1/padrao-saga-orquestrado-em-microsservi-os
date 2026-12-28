import { useEffect, useState, type ReactNode } from 'react'
import { ModalLogin } from './ModalLogin'
import * as usuarios from './usuarioApi'
import { SessaoContexto } from './sessaoContexto'

export function SessaoProvider({ children }: { children: ReactNode }) {
  const [usuario, setUsuario] = useState<usuarios.Usuario | null>(null)
  const [carregando, setCarregando] = useState(true)
  const [loginAberto, setLoginAberto] = useState(false)

  useEffect(() => {
    usuarios
      .usuarioLogado()
      .then(setUsuario)
      .catch(() => setUsuario(null))
      .finally(() => setCarregando(false))
  }, [])

  async function entrar(email: string, senha: string) {
    setUsuario(await usuarios.entrar(email, senha))
  }

  async function sair() {
    await usuarios.sair()
    setUsuario(null)
  }

  return (
    <SessaoContexto.Provider value={{ usuario, carregando, entrar, sair, abrirLogin: () => setLoginAberto(true) }}>
      {children}
      <ModalLogin aberto={loginAberto} aoFechar={() => setLoginAberto(false)} />
    </SessaoContexto.Provider>
  )
}
