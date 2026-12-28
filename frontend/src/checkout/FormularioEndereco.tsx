import { useState, type FormEvent } from 'react'
import { DIGITOS_DO_CEP } from '../compartilhado/cep'
import { ErroApi } from '../compartilhado/https'
import { useConsultaCep } from '../usuario/useConsultaCep'
import type { EnderecoInformado } from '../usuario/usuarioApi'
import type { DadosEndereco, EnderecoEntrega } from './enderecosApi'
import estilos from './Checkout.module.css'

const ENDERECO_VAZIO: EnderecoInformado = { rua: '', bairro: '', cidade: '', estado: '' }

type Props = {
  inicial?: EnderecoEntrega
  aoSalvar: (dados: DadosEndereco) => Promise<void>
  aoCancelar: () => void
}

export function FormularioEndereco({ inicial, aoSalvar, aoCancelar }: Props) {
  const consulta = useConsultaCep(inicial?.cep ?? '')
  const [numero, setNumero] = useState(inicial?.numero ?? '')
  const [complemento, setComplemento] = useState(inicial?.complemento ?? '')
  const [digitado, setDigitado] = useState<EnderecoInformado>(
    inicial
      ? { rua: inicial.rua ?? '', bairro: inicial.bairro ?? '', cidade: inicial.cidade, estado: inicial.estado }
      : ENDERECO_VAZIO,
  )
  const [erro, setErro] = useState('')
  const [salvando, setSalvando] = useState(false)

  async function enviar(evento: FormEvent) {
    evento.preventDefault()
    setErro('')

    if (!consulta.completo) {
      setErro(`O CEP tem ${DIGITOS_DO_CEP} dígitos.`)
      return
    }

    setSalvando(true)
    try {
      await aoSalvar({
        cep: consulta.cep,
        numero,
        complemento,
        enderecoInformado: consulta.foraDoAr || inicial ? digitado : null,
      })
    } catch (falha) {
      setErro(falha instanceof ErroApi ? falha.message : 'Não foi possível salvar o endereço.')
    } finally {
      setSalvando(false)
    }
  }

  const alterar = (campo: keyof EnderecoInformado) => (valor: string) =>
    setDigitado((atual) => ({ ...atual, [campo]: valor }))

  return (
    <form className={estilos.formulario} onSubmit={enviar}>
      <div className={estilos.linha}>
        <label className={estilos.campo}>
          CEP
          <input
            value={consulta.cep}
            onChange={(e) => consulta.alterarCep(e.target.value)}
            onBlur={consulta.validarAoSair}
            required
            inputMode="numeric"
            placeholder="01001-000"
            autoFocus
          />
        </label>
        <label className={estilos.campo}>
          Número
          <input value={numero} onChange={(e) => setNumero(e.target.value)} required />
        </label>
      </div>

      {consulta.buscando && <p className={estilos.dica}>Consultando o CEP...</p>}
      {consulta.endereco && (
        <p className={estilos.enderecoEncontrado}>
          {consulta.endereco.rua}, {consulta.endereco.bairro} · {consulta.endereco.cidade}/{consulta.endereco.estado}
        </p>
      )}
      {consulta.erro && <p className={consulta.foraDoAr ? estilos.dica : estilos.erro}>{consulta.erro}</p>}

      {consulta.foraDoAr && (
        <>
          <label className={estilos.campo}>
            Rua
            <input value={digitado.rua} onChange={(e) => alterar('rua')(e.target.value)} required />
          </label>
          <div className={estilos.linha}>
            <label className={estilos.campo}>
              Bairro
              <input value={digitado.bairro} onChange={(e) => alterar('bairro')(e.target.value)} required />
            </label>
            <label className={estilos.campo}>
              Cidade
              <input value={digitado.cidade} onChange={(e) => alterar('cidade')(e.target.value)} required />
            </label>
          </div>
          <label className={estilos.campo}>
            Estado (UF)
            <input value={digitado.estado} onChange={(e) => alterar('estado')(e.target.value)} maxLength={2} required />
          </label>
        </>
      )}

      <label className={estilos.campo}>
        Complemento (opcional)
        <input value={complemento} onChange={(e) => setComplemento(e.target.value)} />
      </label>

      {erro && (
        <p className={estilos.erro} role="alert">
          {erro}
        </p>
      )}

      <div className={estilos.botoes}>
        <button type="submit" className={estilos.botaoPrincipal} disabled={salvando || consulta.buscando}>
          {salvando ? 'Salvando...' : 'Salvar endereço'}
        </button>
        <button type="button" className={estilos.botaoSecundario} onClick={aoCancelar}>
          Cancelar
        </button>
      </div>
    </form>
  )
}
