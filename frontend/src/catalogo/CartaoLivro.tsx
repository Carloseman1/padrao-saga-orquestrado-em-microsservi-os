import { Link } from 'react-router-dom'
import { CapaLivro } from './CapaLivro'
import type { Disponibilidade, Livro } from './catalogoApi'
import { Preco } from './Preco'
import { SeloDisponibilidade } from './SeloDisponibilidade'
import estilos from './CartaoLivro.module.css'


export function CartaoLivro({ livro, disponibilidade }: { livro: Livro; disponibilidade: Disponibilidade | undefined }) {
  return (
    <Link to={`/livros/${livro.codigo}`} className={estilos.cartao}>
      <div className={estilos.vitrine}>
        <CapaLivro titulo={livro.titulo} capaUrl={livro.capaUrl} />
      </div>
      <div className={estilos.info}>
        <h3 className={estilos.titulo}>{livro.titulo}</h3>
        {livro.autor && <p className={estilos.autor}>{livro.autor}</p>}
        <Preco valor={livro.preco} />
        <span className={estilos.frete}>Frete grátis</span>
        <SeloDisponibilidade disponibilidade={disponibilidade} />
      </div>
    </Link>
  )
}
