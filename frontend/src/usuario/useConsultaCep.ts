import { useRef, useState } from 'react'
import { cepCompleto, cepFormatado, DIGITOS_DO_CEP, somenteDigitos } from '../compartilhado/cep'
import { ErroApi } from '../compartilhado/https'
import { buscarEndereco, type Endereco } from './usuarioApi'

const CEP_FORA_DO_AR = ['CEP_INDISPONIVEL', 'CEP_TIMEOUT']

export function useConsultaCep(inicial = '') {
  const [cep, setCep] = useState(cepFormatado(inicial))
  const [endereco, setEndereco] = useState<Endereco | null>(null)
  const [buscando, setBuscando] = useState(false)
  const [erro, setErro] = useState('')
  const [foraDoAr, setForaDoAr] = useState(false)
  const ultimaConsulta = useRef('')

  async function consultar(digitos: string) {
    ultimaConsulta.current = digitos
    setBuscando(true)
    setErro('')

    try {
      const encontrado = await buscarEndereco(digitos)
      if (ultimaConsulta.current !== digitos) return
      setEndereco(encontrado)
      setForaDoAr(false)
    } catch (falha) {
      if (ultimaConsulta.current !== digitos) return
      setEndereco(null)
      if (falha instanceof ErroApi && CEP_FORA_DO_AR.includes(falha.codigo)) {
        setForaDoAr(true)
        setErro('Não conseguimos consultar o CEP agora. Preencha o endereço abaixo.')
      } else {
        setErro(falha instanceof ErroApi ? falha.message : 'CEP não encontrado.')
      }
    } finally {
      if (ultimaConsulta.current === digitos) setBuscando(false)
    }
  }

  function alterarCep(valor: string) {
    const formatado = cepFormatado(valor)
    const digitos = somenteDigitos(formatado)
    setCep(formatado)
    setErro('')

    if (digitos.length === DIGITOS_DO_CEP) {
      if (digitos !== ultimaConsulta.current) consultar(digitos)
      return
    }

    ultimaConsulta.current = ''
    setEndereco(null)
    setBuscando(false)
  }

  function validarAoSair() {
    const digitos = somenteDigitos(cep)
    if (digitos.length > 0 && digitos.length < DIGITOS_DO_CEP) {
      setErro(`O CEP tem ${DIGITOS_DO_CEP} dígitos.`)
    }
  }

  return {
    cep,
    alterarCep,
    validarAoSair,
    endereco,
    buscando,
    erro,
    foraDoAr,
    completo: cepCompleto(cep),
  }
}
