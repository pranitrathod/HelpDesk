import {Component, OnInit, inject} from '@angular/core';
import {CommonModule} from '@angular/common';
import {FormsModule} from '@angular/forms';
import {HttpClient, HttpErrorResponse} from '@angular/common/http';
import {firstValueFrom} from 'rxjs';

type Priority = 'LOW'|'MEDIUM'|'HIGH'|'CRITICAL';
type Status = 'OPEN'|'IN_PROGRESS'|'WAITING_FOR_USER'|'RESOLVED'|'CLOSED';
interface Ticket {id:number; title:string; description:string; priority:Priority; status:Status; requester:string; assignee:string|null; createdAt:string; slaDueAt:string}
interface Comment {id:number; parentCommentId:number|null; author:string; message:string; createdAt:string}
interface Catalog {id:number; code:string; name:string; description:string; category:string; basePrice:number}
interface Article {id:number; title:string; summary:string; content:string}
interface Bootstrap {csrfToken:string; tickets:Ticket[]; catalog:Catalog[]; articles:Article[]}

@Component({selector:'app-root',standalone:true,imports:[CommonModule,FormsModule],templateUrl:'./app.component.html'})
export class AppComponent implements OnInit {
  private http=inject(HttpClient);
  private csrf='';
  tickets:Ticket[]=[]; comments:Comment[]=[]; catalog:Catalog[]=[]; articles:Article[]=[];
  selected:Ticket|null=null; page='Overview'; query=''; filter='ALL';
  loading=true; busy=false; error=''; notice=''; ready=false;
  title=''; description=''; priority:Priority='MEDIUM'; message=''; replyTo:number|null=null; nextStatus:Status='IN_PROGRESS';
  priorities:Priority[]=['LOW','MEDIUM','HIGH','CRITICAL'];
  statuses:Status[]=['OPEN','IN_PROGRESS','WAITING_FOR_USER','RESOLVED','CLOSED'];
  readonly nav=['Overview','AI Copilot','Tickets','New ticket','Service catalog','Payments','Knowledge base','Architecture'];
  aiText=''; aiResult:Record<string,string>|null=null; aiBusy=false; demoRole='Customer'; paymentStatus='';
  async analyze(){if(!this.aiText.trim()||this.aiBusy)return;this.aiBusy=true;this.aiResult=null;this.error='';try{this.aiResult=await firstValueFrom(this.http.post<Record<string,string>>('/api/demo/intelligence',{text:this.aiText.slice(0,4000)},{headers:this.headers()}));}catch(e){this.fail(e);}finally{this.aiBusy=false;}}
  simulatePayment(){this.paymentStatus='Sandbox transaction approved — no money charged.';}

  ngOnInit(){void this.load();}
  async load(){
    this.loading=true; this.error='';
    try {
      const data=await firstValueFrom(this.http.get<Bootstrap>('/api/demo/bootstrap'));
      this.csrf=data.csrfToken; this.tickets=data.tickets; this.catalog=data.catalog; this.articles=data.articles; this.ready=true;
    } catch(e){this.fail(e);} finally{this.loading=false;}
  }
  statusCount(status:Status){return this.tickets.filter(t=>t.status===status).length;}
  statusShare(status:Status){return this.tickets.length?100*this.statusCount(status)/this.tickets.length:0;}
  get active(){return this.tickets.filter(t=>t.status!=='CLOSED'&&t.status!=='RESOLVED').length;}
  get resolved(){return this.tickets.length-this.active;}
  get overdue(){return this.tickets.filter(t=>t.status!=='CLOSED'&&t.status!=='RESOLVED'&&Date.parse(t.slaDueAt)<Date.now()).length;}
  get visible(){const q=this.query.toLowerCase().trim();return this.tickets.filter(t=>(this.filter==='ALL'||t.status===this.filter)&&(!q||[t.title,t.description,String(t.id)].some(x=>x.toLowerCase().includes(q))));}
  label(v:string){return v.replace(/_/g,' ').toLowerCase().replace(/^./,s=>s.toUpperCase());}
  navigate(p:string){this.page=p;this.selected=null;this.notice='';this.error='';}
  private headers(){return {'X-CSRF-TOKEN':this.csrf};}
  private fail(e:unknown){this.error=e instanceof HttpErrorResponse?(e.error?.message||('Request failed ('+e.status+'). Please retry.')):'Unexpected error. Please retry.';}
  private replace(t:Ticket){this.tickets=this.tickets.some(x=>x.id===t.id)?this.tickets.map(x=>x.id===t.id?t:x):[t,...this.tickets];this.selected=t;}
  async create(){if(this.busy||!this.title.trim()||!this.description.trim())return;this.busy=true;this.error='';try{
    const t=await firstValueFrom(this.http.post<Ticket>('/api/demo/tickets',{title:this.title.trim(),description:this.description.trim(),priority:this.priority},{headers:this.headers()}));
    this.title='';this.description='';this.priority='MEDIUM';this.page='Tickets';this.replace(t);this.comments=[];this.message='';this.replyTo=null;this.nextStatus='IN_PROGRESS';this.notice='Ticket created through Spring Boot.';
  }catch(e){this.fail(e);}finally{this.busy=false;}}
  async select(t:Ticket){this.selected=t;this.page='Tickets';this.comments=[];this.message='';this.replyTo=null;this.nextStatus=t.status==='OPEN'?'IN_PROGRESS':'RESOLVED';this.error='';try{const c=await firstValueFrom(this.http.get<Comment[]>('/api/demo/tickets/'+t.id+'/comments'));if(this.selected?.id===t.id)this.comments=c;}catch(e){this.fail(e);}}
  async change(kind:'assign'|'status'){if(!this.selected||this.busy)return;const id=this.selected.id;this.busy=true;this.error='';try{const t=await firstValueFrom(this.http.patch<Ticket>('/api/demo/tickets/'+id+'/'+kind,kind==='status'?{status:this.nextStatus}:{},{headers:this.headers()}));this.replace(t);this.notice='Ticket updated.';}catch(e){this.fail(e);}finally{this.busy=false;}}
  async comment(){if(!this.selected||!this.message.trim()||this.busy)return;const id=this.selected.id;this.busy=true;this.error='';try{const c=await firstValueFrom(this.http.post<Comment>('/api/demo/tickets/'+id+'/comments',{message:this.message.trim(),parentCommentId:this.replyTo},{headers:this.headers()}));if(this.selected?.id===id)this.comments=[...this.comments,c];this.message='';this.replyTo=null;}catch(e){this.fail(e);}finally{this.busy=false;}}
}
