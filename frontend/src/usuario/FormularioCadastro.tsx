import { useState, type FormEvent } from 'react'
import { DIGITOS_DO_CEP } from '../compartilhado/cep'
import { ErroApi } from '../compartilhado/https'
import { useConsultaCep } from './useConsultaCep'
import { cadastrar, type EnderecoInformado } from './usuarioApi'
import { useSessao } from './useSessao'
import estilos from './Formulario.module.css'

const ENDERECO_VAZIO: EnderecoInformado = { rua: '', bairro: '', cidade: '', estado: '' }

type Props = {
  aoCadastrar: () => void
  aoVoltar: () => void
}

export function FormularioCadastro({ aoCadastrar, aoVoltar }: Props) {
  const { entrar } = useSessao()
  const consulta = useConsultaCep()
  const [nome, setNome] = useState('')
  const [sobrenome, setSobrenome] = useState('')
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const [numero, setNumero] = useState('')
  const [complemento, setComplemento] = useState('')
  const [digitado, setDigitado] = useState<EnderecoInformado>(ENDERECO_VAZIO)
  const [erro, setErro] = useState('')
  const [enviando, setEnviando] = useState(false)

  function alterarEndereco(campo: keyof EnderecoInformado, valor: string) {
    setDigitado((atual) => ({ ...atual, [campo]: valor }))
  }

  async function enviar(evento: FormEvent) {
    evento.preventDefault()
    setErro('')

    if (!consulta.completo) {
      setErro(`O CEP tem ${DIGITOS_DO_CEP} dígitos.`)
      return
    }

    setEnviando(true)
    try {
      await cadastrar({
        nome,
        sobrenome,
        email,
        senha,
        cep: consulta.cep,
        numero,
        complemento,
        enderecoInformado: consulta.foraDoAr ? digitado : null,
      })
      await entrar(email, senha)
      aoCadastrar()
    } catch (falha) {
      setErro(falha instanceof ErroApi ? falha.message : 'Não foi possível criar a conta. Tente de novo.')
    } finally {
      setEnviando(false)
    }
  }

  return (
    <form className={estilos.formulario} onSubmit={enviar}>
      <div className={estilos.linha}>
        <label className={estilos.campo}>
          Nome
          <input value={nome} onChange={(e) => setNome(e.target.value)} required autoComplete="given-name" autoFocus />
        </label>
        <label className={estilos.campo}>
          Sobrenome
          <input value={sobrenome} onChange={(e) => setSobrenome(e.target.value)} required autoComplete="family-name" />
        </label>
      </div>

      <label className={estilos.campo}>
        E-mail
        <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required autoComplete="email" />
      </label>

      <label className={estilos.campo}>
        Senha
        <input
          type="password"
          value={senha}
          onChange={(e) => setSenha(e.target.value)}
          required
          autoComplete="new-password"
        />
        <span className={estilos.dica}>Mínimo de 8 caracteres, com maiúscula, minúscula, número e símbolo (@#$%!*).</span>
      </label>

      <div className={estilos.linhaCep}>
        <label className={estilos.campo}>
          CEP
          <input
            value={consulta.cep}
            onChange={(e) => consulta.alterarCep(e.target.value)}
            onBlur={consulta.validarAoSair}
            required
            inputMode="numeric"
            autoComplete="postal-code"
            placeholder="01001-000"
          />
        </label>
        <label className={estilos.campo}>
          Número
          <input value={numero} onChange={(e) => setNumero(e.target.value)} required />
        </label>
      </div>

      {consulta.buscando && <p className={estilos.dica}>Consultando o CEP...</p>}
      {consulta.endereco && (
        <p className={estilos.endereco}>
          {consulta.endereco.rua}, {consulta.endereco.bairro} · {consulta.endereco.cidade}/{consulta.endereco.estado}
        </p>
      )}
      {consulta.erro && <p className={consulta.foraDoAr ? estilos.dica : estilos.erro}>{consulta.erro}</p>}

      {consulta.foraDoAr && (
        <>
          <label className={estilos.campo}>
            Rua
            <input value={digitado.rua} onChange={(e) => alterarEndereco('rua', e.target.value)} required />
          </label>
          <div className={estilos.linha}>
            <label className={estilos.campo}>
              Bairro
              <input value={digitado.bairro} onChange={(e) => alterarEndereco('bairro', e.target.value)} required />
            </label>
            <label className={estilos.campo}>
              Cidade
              <input value={digitado.cidade} onChange={(e) => alterarEndereco('cidade', e.target.value)} required />
            </label>
          </div>
          <label className={estilos.campo}>
            Estado (UF)
            <input
              value={digitado.estado}
              onChange={(e) => alterarEndereco('estado', e.target.value)}
              required
              maxLength={2}
            />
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

      <button className={estilos.botao} type="submit" disabled={enviando || consulta.buscando}>
        {enviando ? 'Criando a conta...' : 'Criar conta'}
      </button>

      <div className={estilos.alternativas}>
        <button type="button" className={estilos.link} onClick={aoVoltar}>
          Já tenho conta. Entrar
        </button>
      </div>
    </form>
  )
}
