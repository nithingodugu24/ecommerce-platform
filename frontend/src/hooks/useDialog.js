import {useEffect,useRef} from 'react';
export function useDialog(onClose, enabled = true){
 const ref=useRef(null),close=useRef(onClose);close.current=onClose;
 useEffect(()=>{
  const previous=document.activeElement,dialog=ref.current;if(!enabled || !dialog)return;
  const elements=()=>[...dialog.querySelectorAll('button,a[href],input,select,textarea,[tabindex]')].filter(e=>!e.disabled&&e.tabIndex>=0&&e.getClientRects().length);
  (elements()[0]||dialog).focus();
  const key=event=>{
   const modals=document.querySelectorAll('[aria-modal="true"]');if(modals[modals.length-1]!==dialog)return;
   if(event.key==='Escape'){event.preventDefault();close.current?.();}
   if(event.key==='Tab'){const list=elements();if(!list.length){event.preventDefault();return;}const first=list[0],last=list[list.length-1];if(event.shiftKey&&document.activeElement===first){event.preventDefault();last.focus();}else if(!event.shiftKey&&document.activeElement===last){event.preventDefault();first.focus();}}
  };
  dialog.addEventListener('keydown',key);return()=>{dialog.removeEventListener('keydown',key);if(previous?.isConnected)previous.focus();};
 },[enabled]);return ref;
}
