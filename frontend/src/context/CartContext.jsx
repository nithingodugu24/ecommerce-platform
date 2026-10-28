import React,{createContext,useContext,useEffect,useRef,useState} from 'react';
import {api} from '../api/client';
import {useAuth} from './AuthContext';
const CartContext=createContext(null);
const guestItems=()=>{try{return JSON.parse(localStorage.getItem('ecom_guest_cart')||'[]');}catch{return [];}};
export function CartProvider({children}) {
 const {user,isAuthenticated}=useAuth();const owner=isAuthenticated?user.userId:'guest';
 const [state,setState]=useState({owner:'guest',items:guestItems()}),[error,setError]=useState(''),[isCartOpen,setIsCartOpen]=useState(false);
 const current=useRef(owner);current.current=owner;const queue=useRef(Promise.resolve());
 const items=state.owner===owner?state.items:[];
 const hydrate=async cart=>Promise.all(cart.items.map(async item=>{try{return {...await api.products.getById(item.productId),...item};}catch{return {...item,name:item.productId};}}));
 useEffect(()=>{
  let active=true;setState({owner,items:[]});setError('');
  if(owner==='guest'){setState({owner,items:guestItems()});return;}
  queue.current=queue.current.catch(()=>{}).then(async()=>{
   if(current.current!==owner)return;
   try{
    let cart=await api.cart.get();
    for(const guest of guestItems()) {if(current.current!==owner)return;const existing=cart.items.find(i=>i.productId===guest.productId);cart=await api.cart.updateQuantity(guest.productId,Math.max(existing?.quantity||0,guest.quantity));}
    localStorage.removeItem('ecom_guest_cart');const loaded=await hydrate(cart);if(active&&current.current===owner)setState({owner,items:loaded});
   }catch(e){if(active)setError(e.message);}
  });
  return()=>{active=false;};
 },[owner]);
 const mutate=(local,remote)=>{
  const account=owner;
  if(account==='guest'){setState(previous=>{const next=local(previous.owner===account?previous.items:[]);localStorage.setItem('ecom_guest_cart',JSON.stringify(next));return {owner:account,items:next};});return Promise.resolve(true);}
  const operation=queue.current.catch(()=>{}).then(async()=>{
   if(current.current!==account)return false;
   try{setError('');const result=await remote();const loaded=await hydrate(result||{items:[]});if(current.current===account)setState({owner:account,items:loaded});return true;}
   catch(e){if(current.current===account)setError(e.message);return false;}
  });queue.current=operation;return operation;
 };
 const addToCart=(product,quantity=1)=>mutate(list=>{const existing=list.find(i=>i.productId===product.productId);return existing?list.map(i=>i===existing?{...i,quantity:i.quantity+quantity}:i):[...list,{...product,quantity}];},()=>api.cart.addItem(product.productId,quantity));
 const removeFromCart=id=>mutate(list=>list.filter(i=>i.productId!==id),()=>api.cart.removeItem(id));
 const updateQuantity=(id,quantity)=>quantity<=0?removeFromCart(id):mutate(list=>list.map(i=>i.productId===id?{...i,quantity}:i),()=>api.cart.updateQuantity(id,quantity));
 const clearCart=()=>mutate(()=>[],async()=>{await api.cart.clear();return {items:[]};});
 return <CartContext.Provider value={{items,addToCart,updateQuantity,removeFromCart,clearCart,error,totalItems:items.reduce((s,i)=>s+i.quantity,0),totalAmount:items.reduce((s,i)=>s+Number(i.price)*i.quantity,0),isCartOpen,setIsCartOpen}}>{error&&<div role="alert" className="p-3 bg-red-50 text-red-700">Cart: {error}</div>}{children}</CartContext.Provider>;
}
export const useCart=()=>useContext(CartContext);
