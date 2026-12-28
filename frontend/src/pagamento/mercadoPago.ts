const ENDERECO_DO_SDK = 'https://sdk.mercadopago.com/js/v2'

export type NomeDoCampo = 'cardNumber' | 'expirationDate' | 'securityCode'

type EventosDoCampo = {
  binChange: { bin: string | null }
  validityChange: { field: NomeDoCampo; errorMessages: { message: string; cause: string }[] }
  blur: { field: NomeDoCampo }
}

export type CampoSeguro = {
  mount(idDoElemento: string): CampoSeguro
  unmount(): void
  update(propriedades: { settings?: unknown }): CampoSeguro
  on<E extends keyof EventosDoCampo>(evento: E, aoAcontecer: (dados: EventosDoCampo[E]) => void): CampoSeguro
}

export type MeioDePagamento = {
  id: string
  name: string
  payment_type_id: string
  settings: { card_number: unknown; security_code: unknown }[]
}

export type Parcelamento = {
  installments: number
  installment_amount: number
  total_amount: number
  recommended_message: string
}

export type MercadoPago = {
  fields: {
    create(
      campo: NomeDoCampo,
      opcoes: { placeholder?: string; srLabel?: string; style?: Record<string, string> },
    ): CampoSeguro
    createCardToken(titular: {
      cardholderName: string
      identificationType: string
      identificationNumber: string
    }): Promise<{ id: string; last_four_digits: string } | undefined>
  }
  getPaymentMethods(filtro: { bin: string }): Promise<{ results: MeioDePagamento[] }>
  getInstallments(filtro: {
    amount: string
    bin: string
  }): Promise<{ payment_method_id: string; payment_type_id: string; payer_costs: Parcelamento[] }[]>
}

declare global {
  interface Window {
    MercadoPago?: new (chavePublica: string, opcoes: { locale: string }) => MercadoPago
  }
}

function baixarSdk(): Promise<void> {
  return new Promise((resolver, rejeitar) => {
    const script = document.createElement('script')
    script.src = ENDERECO_DO_SDK
    script.onload = () => resolver()
    script.onerror = () => {
      script.remove()
      rejeitar(new Error('O MercadoPago.js não carregou.'))
    }
    document.head.appendChild(script)
  })
}

async function criarInstancia(): Promise<MercadoPago> {
  const chavePublica = import.meta.env.VITE_MP_PUBLIC_KEY
  if (!chavePublica) throw new Error('VITE_MP_PUBLIC_KEY não foi configurada.')
  if (!window.MercadoPago) await baixarSdk()
  if (!window.MercadoPago) throw new Error('O MercadoPago.js não carregou.')
  return new window.MercadoPago(chavePublica, { locale: 'pt-BR' })
}

let instancia: Promise<MercadoPago> | null = null

export function carregarMercadoPago(): Promise<MercadoPago> {
  instancia ??= criarInstancia().catch((falha) => {
    instancia = null
    throw falha
  })
  return instancia
}
