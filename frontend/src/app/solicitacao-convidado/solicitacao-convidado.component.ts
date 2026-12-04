import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-solicitacao-convidado', standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `<main class="request-card"><a routerLink="/login">BICentral</a><h1>Solicitar acesso para avaliação</h1>
    <p>Preencha seus dados. O acesso só será liberado depois de uma análise e terá prazo e limite de uso. Se aprovado, você receberá um e-mail com as instruções para acessar o sistema.</p>
    <form (ngSubmit)="enviar()"><label>Nome<input name="nome" [(ngModel)]="nome" required maxlength="120"></label>
      <label>E-mail<input name="email" type="email" [(ngModel)]="email" required maxlength="254"></label>
      <label>Instituição e motivo do acesso<textarea name="motivo" [(ngModel)]="justificativa" required maxlength="1000"></textarea></label>
      <button [disabled]="enviando">{{ enviando ? 'Enviando…' : 'Enviar solicitação' }}</button>
    </form><div *ngIf="mensagem" class="feedback" [class.ok]="mensagemOk" [class.erro]="!mensagemOk" role="status" aria-live="polite">{{ mensagem }}</div>
  </main>`,
  styles: [`.request-card{max-width:560px;margin:6vh auto;padding:2rem;background:white;border-radius:16px;box-shadow:0 12px 40px #102a431c;font:16px Arial;color:#17324d}h1{margin-top:2rem}label{display:block;margin:1rem 0;font-weight:600}input,textarea{display:block;width:100%;box-sizing:border-box;padding:.8rem;margin-top:.4rem;border:1px solid #cbd5e1;border-radius:8px;font:inherit}textarea{min-height:120px}button{background:#126b57;color:white;border:0;border-radius:8px;padding:.8rem 1.2rem;font:inherit;cursor:pointer}button:disabled{opacity:.6}.feedback{margin-top:1.2rem;padding:1rem;border-radius:8px;line-height:1.5}.feedback.ok{background:#ecfdf5;color:#166534}.feedback.erro{background:#fef2f2;color:#991b1b}`]
})
export class SolicitacaoConvidadoComponent {
  nome=''; email=''; justificativa=''; mensagem=''; mensagemOk=false; enviando=false;
  constructor(private http: HttpClient) {}
  enviar(): void {
    if (this.enviando) return;
    this.enviando=true; this.mensagem='';
    this.http.post<{mensagem:string}>('/api/admin/convidados/solicitar',{nome:this.nome,email:this.email,justificativa:this.justificativa}).subscribe({
      next:r=>{this.mensagem=r.mensagem;this.mensagemOk=true;this.enviando=false;this.nome='';this.email='';this.justificativa='';},
      error:e=>{this.mensagem=e?.error?.mensagem||'Não foi possível enviar a solicitação. Tente novamente.';this.mensagemOk=false;this.enviando=false;}
    });
  }
}
