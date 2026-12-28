import { useState, type FormEvent, type ReactNode } from 'react'
import { moeda } from '../compartilhado/moeda'
import { bandeiraDoMeio } from './bandeira'
import { CartaoVisual } from './CartaoVisual'
import type { PagamentoEscolhido } from './pagamentosApi'
import { ID_DO_CAMPO, useCartaoMercadoPago } from './useCartaoMercadoPago'
import estilos from './FormularioCartao.module.css'

type Props = {
  valor: number
  textoDoBotao: string
  aoEscolher: (pagamento: PagamentoEscolhido) => void | Promise<void>
}

const DIGITOS_DO_CPF = 11

function cpfFormatado(valor: string): string {
  return valor
    .replace(/\D/g, '')
    .slice(0, DIGITOS_DO_CPF)
    .replace(/(\d{3})(\d)/, '$1.$2')
    .replace(/(\d{3})(\d)/, '$1.$2')
    .replace(/(\d{3})(\d{1,2})$/, '$1-$2')
}

export function FormularioCartao({ valor, textoDoBotao, aoEscolher }: Props) {
  const { pronto, erroAoCarregar, erroDe, erroDoCartao, meio, parcelamentos, gerarToken } = useCartaoMercadoPago(valor)
  const [nomeTitular, setNomeTitular] = useState('')
  const [cpf, setCpf] = useState('')
  const [quantidade, setQuantidade] = useState(1)
  const [tentouEnviar, setTentouEnviar] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState('')

  const bandeira = bandeiraDoMeio(meio)
  const parcelamento = parcelamentos.find((opcao) => opcao.installments === quantidade) ?? parcelamentos[0]
  const erroDoNome = tentouEnviar && !nomeTitular.trim() ? 'Informe o nome do titular.' : ''
  const digitosDoCpf = cpf.replace(/\D/g, '')
  const erroDoCpf = tentouEnviar && digitosDoCpf.length !== DIGITOS_DO_CPF ? 'Informe os 11 números do CPF.' : ''

  async function enviar(evento: FormEvent) {
    evento.preventDefault()
    setTentouEnviar(true)
    setErro('')
    if (!nomeTitular.trim() || digitosDoCpf.length !== DIGITOS_DO_CPF) return
    if (!meio || !parcelamento) {
      setErro(erroDoCartao || 'Informe o número do cartão para ver as parcelas.')
      return
    }

    setEnviando(true)
    try {
      const token = await gerarToken(nomeTitular.trim(), digitosDoCpf)
      await aoEscolher({
        dados: {
          formaPagamento: 'CARTAO',
          cartao: { token: token.id, bandeira: meio.id, tipo: meio.payment_type_id, parcelas: parcelamento.installments },
        },
        resumo: `${bandeira.nome} final ${token.final} · ${parcelamento.installments}x de ${moeda(parcelamento.installment_amount)}`,
        total: parcelamento.total_amount,
      })
    } catch {
      setErro('Não foi possível validar o cartão. Confira os dados e tente de novo.')
    } finally {
      setEnviando(false)
    }
  }

  if (erroAoCarregar) {
    return (
      <p className={estilos.erroServidor} role="alert">
        {erroAoCarregar}
      </p>
    )
  }

  return (
    <div className={estilos.layout}>
      <CartaoVisual nomeTitular={nomeTitular} bandeira={bandeira} />

      <form className={estilos.formulario} onSubmit={enviar} noValidate>
        <CampoDoMercadoPago
          id={ID_DO_CAMPO.cardNumber}
          rotulo="Número do cartão"
          erro={erroDe('cardNumber') || erroDoCartao}
          ajuda={bandeira.nome && `Bandeira reconhecida: ${bandeira.nome}`}
        />

        <Campo rotulo="Nome do titular" erro={erroDoNome} ajuda="Como está impresso no cartão.">
          <input
            autoComplete="cc-name"
            value={nomeTitular}
            onChange={(e) => setNomeTitular(e.target.value.toUpperCase())}
          />
        </Campo>

        <div className={estilos.linha}>
          <CampoDoMercadoPago id={ID_DO_CAMPO.expirationDate} rotulo="Validade" erro={erroDe('expirationDate')} />
          <CampoDoMercadoPago
            id={ID_DO_CAMPO.securityCode}
            rotulo="CVV"
            erro={erroDe('securityCode')}
          />
        </div>

        <Campo rotulo="CPF do titular" erro={erroDoCpf}>
          <input
            inputMode="numeric"
            autoComplete="off"
            placeholder="000.000.000-00"
            value={cpf}
            onChange={(e) => setCpf(cpfFormatado(e.target.value))}
          />
        </Campo>

        <Campo rotulo="Parcelas" erro="">
          <select
            value={parcelamento?.installments ?? ''}
            onChange={(e) => setQuantidade(Number(e.target.value))}
            disabled={parcelamentos.length === 0}
          >
            {parcelamentos.length === 0 && <option value="">Informe o número do cartão</option>}
            {parcelamentos.map((opcao) => (
              <option key={opcao.installments} value={opcao.installments}>
                {opcao.recommended_message}
              </option>
            ))}
          </select>
        </Campo>

        <p className={estilos.ajuda}>Os dados do cartão vão direto para o Mercado Pago e não passam pela livraria.</p>

        {erro && (
          <p className={estilos.erroServidor} role="alert">
            {erro}
          </p>
        )}

        <div className={estilos.botoes}>
          <button type="submit" className={estilos.botaoPrincipal} disabled={!pronto || enviando}>
            {enviando ? 'Enviando...' : textoDoBotao}
          </button>
        </div>
      </form>
    </div>
  )
}

type PropsDoCampo = { rotulo: string; erro: string; ajuda?: string }

function Campo({ rotulo, erro, ajuda, children }: PropsDoCampo & { children: ReactNode }) {
  return (
    <label className={`${estilos.campo} ${erro ? estilos.comErro : ''}`}>
      {rotulo}
      {children}
      <Mensagem erro={erro} ajuda={ajuda} />
    </label>
  )
}

function CampoDoMercadoPago({ id, rotulo, erro, ajuda }: PropsDoCampo & { id: string }) {
  return (
    <div className={`${estilos.campo} ${erro ? estilos.comErro : ''}`}>
      {rotulo}
      <div id={id} className={estilos.campoSeguro} />
      <Mensagem erro={erro} ajuda={ajuda} />
    </div>
  )
}

function Mensagem({ erro, ajuda }: { erro: string; ajuda?: string }) {
  if (erro) return <span className={estilos.erro}>{erro}</span>
  return ajuda ? <span className={estilos.ajuda}>{ajuda}</span> : null
}
