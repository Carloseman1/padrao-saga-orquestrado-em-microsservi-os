export type Bandeira = {
  nome: string
  plastico: string
}

const BANDEIRAS: Record<string, Bandeira> = {
  visa: { nome: 'Visa', plastico: 'linear-gradient(135deg,#1A1F71 0%,#2A3BA0 55%,#4058C7 100%)' },
  master: { nome: 'Mastercard', plastico: 'linear-gradient(135deg,#1A1A1A 0%,#C1121F 55%,#F79E1B 100%)' },
  amex: { nome: 'American Express', plastico: 'linear-gradient(135deg,#0B4D6C 0%,#2E77BC 55%,#6FB1DC 100%)' },
  elo: { nome: 'Elo', plastico: 'linear-gradient(135deg,#000000 0%,#2B2B2B 55%,#FFCB05 100%)' },
  hipercard: { nome: 'Hipercard', plastico: 'linear-gradient(135deg,#6B1014 0%,#B3131B 55%,#E4262C 100%)' },
}

const PLASTICO_PADRAO = 'linear-gradient(135deg,#2a1b12 0%,#5a3720 55%,#8a5a36 100%)'

export function bandeiraDoMeio(meio: { id: string; name: string } | null): Bandeira {
  if (!meio) return { nome: '', plastico: PLASTICO_PADRAO }
  return BANDEIRAS[meio.id] ?? { nome: meio.name, plastico: PLASTICO_PADRAO }
}
