export const DIGITOS_DO_CEP = 8

export function somenteDigitos(valor: string): string {
  return valor.replace(/\D/g, '')
}

export function cepFormatado(valor: string): string {
  const digitos = somenteDigitos(valor).slice(0, DIGITOS_DO_CEP)

  if (digitos.length <= 5) {
    return digitos
  }

  return `${digitos.slice(0, 5)}-${digitos.slice(5)}`
}

export function cepCompleto(valor: string): boolean {
  return somenteDigitos(valor).length === DIGITOS_DO_CEP
}
