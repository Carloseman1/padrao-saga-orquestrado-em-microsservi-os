import { Outlet, Route, Routes } from 'react-router-dom'
import { Carrinho } from './carrinho/Carrinho'
import { Catalogo } from './catalogo/Catalogo'
import { LivroDetalhe } from './catalogo/LivroDetalhe'
import { FinalizarCompra } from './checkout/FinalizarCompra'
import { AcompanhamentoPedido } from './pedido/AcompanhamentoPedido'
import { MeusPedidos } from './pedido/MeusPedidos'
import { Cabecalho } from './compartilhado/Cabecalho'
import { Login } from './usuario/Login'

function ComCabecalho() {
  return (
    <>
      <Cabecalho />
      <Outlet />
    </>
  )
}

export default function App() {
  return (
    <Routes>
      <Route element={<ComCabecalho />}>
        <Route path="/" element={<Catalogo />} />
        <Route path="/livros/:codigo" element={<LivroDetalhe />} />
        <Route path="/carrinho" element={<Carrinho />} />
        <Route path="/finalizar-compra" element={<FinalizarCompra />} />
        <Route path="/pedidos/:id" element={<AcompanhamentoPedido />} />
        <Route path="/meus-pedidos" element={<MeusPedidos />} />
      </Route>
      <Route path="/login" element={<Login />} />
    </Routes>
  )
}
