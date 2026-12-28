import { useEffect, useState } from 'react'
import { cepFormatado } from '../compartilhado/cep'
import { ErroApi } from '../compartilhado/https'
import {
  adicionarEndereco,
  alterarEndereco,
  LIMITE_DE_ENDERECOS,
  listarEnderecos,
  removerEndereco,
  type DadosEndereco,
  type EnderecoEntrega,
} from './enderecosApi'
import { FormularioEndereco } from './FormularioEndereco'
import estilos from './Checkout.module.css'

type Edicao = { tipo: 'novo' } | { tipo: 'alterar'; endereco: EnderecoEntrega } | null

type Props = {
  selecionado: EnderecoEntrega | null
  aoSelecionar: (endereco: EnderecoEntrega | null) => void
  aoContinuar: () => void
}

export function EtapaEndereco({ selecionado, aoSelecionar, aoContinuar }: Props) {
  const [enderecos, setEnderecos] = useState<EnderecoEntrega[]>([])
  const [carregando, setCarregando] = useState(true)
  const [edicao, setEdicao] = useState<Edicao>(null)
  const [erro, setErro] = useState('')

  useEffect(() => {
    listarEnderecos()
      .then((lista) => {
        setEnderecos(lista)
        if (lista.length === 0) setEdicao({ tipo: 'novo' })
      })
      .catch(() => setErro('Não foi possível carregar seus endereços.'))
      .finally(() => setCarregando(false))
  }, [])

  useEffect(() => {
    if (!selecionado && enderecos.length > 0) aoSelecionar(enderecos[0])
  }, [enderecos, selecionado, aoSelecionar])

  async function salvar(dados: DadosEndereco) {
    if (edicao?.tipo === 'alterar') {
      const alterado = await alterarEndereco(edicao.endereco.id, dados)
      setEnderecos((atuais) => atuais.map((e) => (e.id === alterado.id ? alterado : e)))
      aoSelecionar(alterado)
    } else {
      const novo = await adicionarEndereco(dados)
      setEnderecos((atuais) => [...atuais, novo])
      aoSelecionar(novo)
    }
    setEdicao(null)
  }

  async function excluir(endereco: EnderecoEntrega) {
    setErro('')
    try {
      await removerEndereco(endereco.id)
      const restantes = enderecos.filter((e) => e.id !== endereco.id)
      setEnderecos(restantes)
      if (selecionado?.id === endereco.id) aoSelecionar(restantes[0] ?? null)
      if (restantes.length === 0) setEdicao({ tipo: 'novo' })
    } catch (falha) {
      setErro(falha instanceof ErroApi ? falha.message : 'Não foi possível excluir o endereço.')
    }
  }

  if (carregando) return <p className={estilos.dica}>Carregando seus endereços...</p>

  const noLimite = enderecos.length >= LIMITE_DE_ENDERECOS

  return (
    <div className={estilos.etapaConteudo}>
      {erro && (
        <p className={estilos.erro} role="alert">
          {erro}
        </p>
      )}

      {enderecos.length > 0 && (
        <div className={estilos.opcoes} role="radiogroup" aria-label="Endereço de entrega">
          {enderecos.map((endereco) => (
            <label
              key={endereco.id}
              className={`${estilos.opcao} ${selecionado?.id === endereco.id ? estilos.opcaoAtiva : ''}`}
            >
              <input
                type="radio"
                name="endereco"
                checked={selecionado?.id === endereco.id}
                onChange={() => aoSelecionar(endereco)}
              />
              <span className={estilos.opcaoTexto}>
                <strong>
                  {endereco.rua ?? 'Endereço'}, {endereco.numero}
                  {endereco.complemento ? ` - ${endereco.complemento}` : ''}
                </strong>
                <span>
                  {endereco.bairro ? `${endereco.bairro} · ` : ''}
                  {endereco.cidade}/{endereco.estado} · CEP {cepFormatado(endereco.cep)}
                </span>
              </span>
              <span className={estilos.opcaoAcoes}>
                <button type="button" className={estilos.link} onClick={() => setEdicao({ tipo: 'alterar', endereco })}>
                  Editar
                </button>
                <button type="button" className={estilos.link} onClick={() => excluir(endereco)}>
                  Excluir
                </button>
              </span>
            </label>
          ))}
        </div>
      )}

      {edicao ? (
        <div className={estilos.caixaFormulario}>
          <h3 className={estilos.subtitulo}>{edicao.tipo === 'novo' ? 'Novo endereço' : 'Editar endereço'}</h3>
          <FormularioEndereco
            key={edicao.tipo === 'alterar' ? edicao.endereco.id : 'novo'}
            inicial={edicao.tipo === 'alterar' ? edicao.endereco : undefined}
            aoSalvar={salvar}
            aoCancelar={() => setEdicao(enderecos.length === 0 ? { tipo: 'novo' } : null)}
          />
        </div>
      ) : (
        <div className={estilos.adicionar}>
          <button
            type="button"
            className={estilos.botaoSecundario}
            onClick={() => setEdicao({ tipo: 'novo' })}
            disabled={noLimite}
          >
            + Adicionar endereço
          </button>
          {noLimite && (
            <span className={estilos.dica}>
              Você pode salvar até {LIMITE_DE_ENDERECOS} endereços. Exclua um para adicionar outro.
            </span>
          )}
        </div>
      )}

      <button type="button" className={estilos.botaoPrincipal} onClick={aoContinuar} disabled={!selecionado || !!edicao}>
        Usar este endereço
      </button>
    </div>
  )
}
