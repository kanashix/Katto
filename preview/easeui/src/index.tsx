// Adapted from EaseUI (MIT), commit 8292b45cc31d17b824d1caed6867b8f60428822a.
// See LICENSE-EASEUI and docs/design/easeui-integration.md.
import React, {type KeyboardEvent, useId} from 'react';
import {createRoot, type Root} from 'react-dom/client';
import {flushSync} from 'react-dom';
import {AnimatePresence, motion, MotionConfig, useReducedMotion} from 'motion/react';

type Tab = {id:string; label:string; iconSVG?:string};
type NavProps = {value:string; tabs:Tab[]; onChange:(id:string)=>void; label?:string; panelId?:string};
type ThemeProps = {isDark:boolean; onToggle:(button:HTMLButtonElement)=>void};
type Props = NavProps | ThemeProps;
type Handle<T> = {update:(props:T)=>void; unmount:()=>void};
const springLayout = {type:'spring', duration:.22, bounce:0} as const;
const indicatorTransition = {duration:.2, ease:[.23,1,.32,1] as [number,number,number,number]};
const keys = new Set(['ArrowRight','ArrowLeft','Home','End']);
function moveFocus(event:KeyboardEvent<HTMLDivElement>) {
  if(!keys.has(event.key)) return;
  const buttons = Array.from(event.currentTarget.querySelectorAll<HTMLButtonElement>('[role="tab"]:not(:disabled)'));
  const index = buttons.indexOf(document.activeElement as HTMLButtonElement);
  if(index<0 || !buttons.length) return;
  event.preventDefault();
  const next=event.key==='Home'?0:event.key==='End'?buttons.length-1:(index+(event.key==='ArrowRight'?1:-1)+buttons.length)%buttons.length;
  buttons[next].focus(); buttons[next].click();
}
function ExpandableTabs({value,tabs,onChange,panelId,label='Navegação principal'}:NavProps) {
  const uid=useId(); const reduce=useReducedMotion();
  return <MotionConfig reducedMotion="user"><div role="tablist" aria-label={label} onKeyDown={moveFocus} className="ease-expandable">
    {tabs.map(tab=>{const active=tab.id===value;return <button key={tab.id} type="button" role="tab" id={`${uid}-tab-${tab.id}`} aria-controls={panelId} aria-label={tab.label} aria-selected={active} tabIndex={active?0:-1} onClick={()=>onChange(tab.id)} className="ease-expandable__tab">
      {active&&<motion.span layoutId={`${uid}-indicator`} transition={reduce?{duration:0}:springLayout} className="ease-expandable__indicator" aria-hidden="true"/>}
      <span className="ease-expandable__icon" aria-hidden="true" dangerouslySetInnerHTML={{__html:tab.iconSVG||''}}/>
      <motion.span initial={false} animate={{width:active?'auto':0,opacity:active?1:0}} transition={reduce?{duration:0}:springLayout} className="ease-expandable__label" aria-hidden="true">{tab.label}</motion.span>
    </button>})}
  </div></MotionConfig>;
}
function Tabs({value,tabs,onChange,panelId,label='Filtrar lançamentos'}:NavProps) {
  const uid=useId(); const reduce=useReducedMotion();
  return <MotionConfig transition={reduce?{duration:0}:indicatorTransition}><motion.div layoutRoot className="ease-tabs-root"><div role="tablist" aria-label={label} onKeyDown={moveFocus} className="ease-tabs">
    {tabs.map(tab=>{const active=tab.id===value;return <button key={tab.id} type="button" role="tab" id={`${uid}-tab-${tab.id}`} aria-controls={panelId} aria-selected={active} tabIndex={active?0:-1} onClick={()=>onChange(tab.id)} className="ease-tabs__tab">
      {active&&<motion.span aria-hidden="true" layoutId={`${uid}-tab-indicator`} className="ease-tabs__indicator"/>}<span className="ease-tabs__text">{tab.label}</span>
    </button>})}
  </div></motion.div></MotionConfig>;
}
function ThemeToggle({isDark,onToggle}:ThemeProps) {
  const reduce=useReducedMotion();
  return <button type="button" className="ease-theme-toggle" aria-label={isDark?'Ativar tema claro':'Ativar tema escuro'} onClick={e=>onToggle(e.currentTarget)}>
    <AnimatePresence mode="popLayout" initial={false}><motion.span key={isDark?'sun':'moon'} initial={reduce?false:{opacity:0,scale:.6}} animate={{opacity:1,scale:1}} exit={{opacity:0,scale:reduce?1:.6,transition:{duration:reduce?0:.1}}} transition={{duration:reduce?0:.15,ease:[.23,1,.32,1]}} className="ease-theme-toggle__icon" aria-hidden="true">{isDark?<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.93 4.93l1.42 1.42m11.3 11.3 1.42 1.42M2 12h2m16 0h2M4.93 19.07l1.42-1.42m11.3-11.3 1.42-1.42"/></svg>:<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M20.9 13A9 9 0 0 1 11 3.1 9 9 0 1 0 20.9 13Z"/></svg>}</motion.span></AnimatePresence>
  </button>;
}
// Separate React roots remain stable across updates so keyboard focus survives.
const roots=new WeakMap<Element,Root>();
function mount<T extends Props>(element:Element, props:T, Component:React.ComponentType<T>):Handle<T> {
  let root=roots.get(element);if(!root){root=createRoot(element);roots.set(element,root)}
  const selected=root;
  const update=(next:T)=>flushSync(()=>selected.render(<Component {...next}/>));
  update(props);
  return {update,unmount:()=>{selected.unmount();roots.delete(element)}};
}
(window as Window & {KattoEaseUI?:unknown}).KattoEaseUI={mountNav:(el:Element,p:NavProps)=>mount(el,p,ExpandableTabs),mountTabs:(el:Element,p:NavProps)=>mount(el,p,Tabs),mountTheme:(el:Element,p:ThemeProps)=>mount(el,p,ThemeToggle)};
