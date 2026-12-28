import { useEffect, useRef, useState } from 'react'
import {
  carregarMercadoPago,
  type CampoSeguro,
  type MeioDePagamento,
  type MercadoPago,
  type NomeDoCampo,
  type Parcelamento,
} from './mercadoPago'

export const ID_DO_CAMPO: Record<NomeDoCampo, string> = {
  cardNumber: 'mp-numero-do-cartao',
  expirationDate: 'mp-validade-do-cartao',
  securityCode: 'mp-codigo-de-seguranca',
}

const OPCOES: Record<NomeDoCampo, { placeholder: string; srLabel: string }> = {
  cardNumber: { placeholder: '0000 0000 0000 0000', srLabel: 'Número do cartão' },
  expirationDate: { placeholder: 'MM/AA', srLabel: 'Validade' },
  securityCode: { placeholder: 'CVV', srLabel: 'Código de segurança' },
}

const MENSAGENS: Record<NomeDoCampo, string> = {
  cardNumber: 'Confira o número do cartão.',
  expirationDate: 'Informe a validade como MM/AA.',
  securityCode: 'Confira o código de segurança.',
}

const ESTILO = { fontSize: '16px', color: '#1f1d1a' }

const SEM_ERROS: Record<NomeDoCampo, string> = { cardNumber: '', expirationDate: '', securityCode: '' }

async function consultarCartao(mp: MercadoPago, bin: string, valor: number) {
  const { results } = await mp.getPaymentMethods({ bin })
  const meio = results.find((resultado) => resultado.payment_type_id === 'credit_card') ?? results[0]
  if (!meio) return null

  if (meio.payment_type_id !== 'credit_card') {
    const aVista: Parcelamento = {
      installments: 1,
      installment_amount: valor,
      total_amount: valor,
      recommended_message: 'À vista',
    }
    return { meio, parcelamentos: [aVista] }
  }

  const opcoes = await mp.getInstallments({ amount: valor.toFixed(2), bin })
  const doMeio = opcoes.find((o) => o.payment_method_id === meio.id && o.payment_type_id === meio.payment_type_id)
  return { meio, parcelamentos: doMeio?.payer_costs ?? [] }
}

export function useCartaoMercadoPago(valor: number) {
  const mercadoPago = useRef<MercadoPago | null>(null)
  const [pronto, setPronto] = useState(false)
  const [erroAoCarregar, setErroAoCarregar] = useState('')
  const [erros, setErros] = useState(SEM_ERROS)
  const [tocados, setTocados] = useState<NomeDoCampo[]>([])
  const [meio, setMeio] = useState<MeioDePagamento | null>(null)
  const [parcelamentos, setParcelamentos] = useState<Parcelamento[]>([])
  const [erroDoCartao, setErroDoCartao] = useState('')

  useEffect(() => {
    let ativo = true
    let binAtual: string | null = null
    const montados: CampoSeguro[] = []

    function montar(mp: MercadoPago) {
      const criar = (nome: NomeDoCampo) => {
        const campo = mp.fields.create(nome, { ...OPCOES[nome], style: ESTILO }).mount(ID_DO_CAMPO[nome])
        montados.push(campo)
        campo.on('validityChange', ({ errorMessages }) =>
          setErros((atuais) => ({ ...atuais, [nome]: errorMessages.length > 0 ? MENSAGENS[nome] : '' })),
        )
        campo.on('blur', () => setTocados((atuais) => (atuais.includes(nome) ? atuais : [...atuais, nome])))
        return campo
      }

      const numero = criar('cardNumber')
      criar('expirationDate')
      const codigo = criar('securityCode')

      numero.on('binChange', async ({ bin }) => {
        if (bin === binAtual) return
        binAtual = bin
        setMeio(null)
        setParcelamentos([])
        setErroDoCartao('')
        if (!bin) return

        const aindaVale = () => ativo && bin === binAtual
        try {
          const cartao = await consultarCartao(mp, bin, valor)
          if (!aindaVale()) return
          if (!cartao || cartao.parcelamentos.length === 0) {
            setErroDoCartao('Este cartão não é aceito para esta compra. Use outro cartão ou o Pix.')
            return
          }
          const regras = cartao.meio.settings[0]
          if (regras) {
            numero.update({ settings: regras.card_number })
            codigo.update({ settings: regras.security_code })
          }
          setMeio(cartao.meio)
          setParcelamentos(cartao.parcelamentos)
        } catch {
          if (!aindaVale()) return
          binAtual = null
          setErroDoCartao('Não foi possível consultar as parcelas. Digite o número do cartão de novo.')
        }
      })
    }

    carregarMercadoPago()
      .then((mp) => {
        if (!ativo) return
        mercadoPago.current = mp
        montar(mp)
        setPronto(true)
      })
      .catch(() => {
        if (ativo) setErroAoCarregar('O pagamento com cartão está indisponível agora. Tente de novo ou pague com Pix.')
      })

    return () => {
      ativo = false
      montados.forEach((campo) => campo.unmount())
      setPronto(false)
      setMeio(null)
      setParcelamentos([])
      setErroDoCartao('')
      setErros(SEM_ERROS)
      setTocados([])
    }
  }, [valor])

  async function gerarToken(nomeTitular: string, cpf: string) {
    setTocados(['cardNumber', 'expirationDate', 'securityCode'])
    const token = await mercadoPago.current?.fields.createCardToken({
      cardholderName: nomeTitular,
      identificationType: 'CPF',
      identificationNumber: cpf,
    })
    if (!token) throw new Error('O Mercado Pago não gerou o token do cartão.')
    return { id: token.id, final: token.last_four_digits }
  }

  const erroDe = (campo: NomeDoCampo) => (tocados.includes(campo) ? erros[campo] : '')

  return { pronto, erroAoCarregar, erroDe, erroDoCartao, meio, parcelamentos, gerarToken }
}
