import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

export interface UsuarioResumo {
  id: number;
  nome: string;
  email: string;
}

export interface AdminSistema {
  usuarioId: number;
  nome: string | null;
  email: string | null;
}

export interface GerenteDepartamento {
  id: number;
  usuarioId: number;
  usuarioNome: string | null;
  usuarioEmail: string | null;
  departamento: string;
  tipoUnidade: 'UA' | 'UG' | null;
  createdAt: string;
}

export interface UsuarioResponsavel {
  id: number;
  usuarioId: number;
  usuarioNome: string | null;
  usuarioEmail: string | null;
  nomeResponsavel: string;
  createdAt: string;
}

export interface ResponsavelPendente {
  usuarioId: number;
  usuarioNome: string | null;
  usuarioEmail: string | null;
  nomeResponsavel: string;
  /** Username de outra conta que já tem esse nome do PAT, ou null. */
  vinculadoA: string | null;
  criadoEm: string;
}

export interface ConfiguracaoNotificacao {
  id: number;
  limiteBaixoPct: number;
  limiteBomPct: number;
}

export interface TesterProiap {
  usuarioId: number | null;
  nome: string | null;
  email: string | null;
  gastoIndividual: number;
  limite: number;
  criadoEm: string;
  pendente: boolean;
}

export interface TesterAdicionadoResponse {
  pendente: boolean;
  mensagem: string;
}

export interface Convidado {
  usuarioId: number | null;
  nome: string | null;
  email: string | null;
  criadoEm: string;
  pendente: boolean;
  gasto: number;
  limite: number;
  expiraEm: string | null;
  expirado: boolean;
}

export interface SolicitacaoConvidado { email: string; nome: string; justificativa: string; criadoEm: string; }

export interface ConvidadoAdicionadoResponse {
  pendente: boolean;
  mensagem: string;
}

export interface ConfiguracaoUft {
  id: number;
  tipoApi: string;
  url: string;
  tokenConfigurado: boolean;
  ativo: boolean;
  ultimaExecucao?: string;
  ultimoStatus?: string;
  ultimaMensagem?: string;
}

export interface ConfiguracaoUftRequest {
  url: string;
  token?: string;
  ativo: boolean;
}

export interface ResultadoTesteUft {
  sucesso: boolean;
  mensagem: string;
}

@Injectable({
  providedIn: 'root'
})
export class AdminService {
  private apiURL = '/api/admin';

  constructor(private http: HttpClient) {}

  souAdmin(): Observable<{ admin: boolean }> {
    return this.http.get<{ admin: boolean }>(`${this.apiURL}/sou-admin`);
  }

  listarUsuarios(): Observable<UsuarioResumo[]> {
    return this.http.get<UsuarioResumo[]>(`${this.apiURL}/usuarios`);
  }

  listarAdmins(): Observable<AdminSistema[]> {
    return this.http.get<AdminSistema[]>(`${this.apiURL}/admins`);
  }

  adicionarAdmin(usuarioId: number): Observable<void> {
    return this.http.post<void>(`${this.apiURL}/admins`, { usuarioId });
  }

  removerAdmin(usuarioId: number): Observable<void> {
    return this.http.delete<void>(`${this.apiURL}/admins/${usuarioId}`);
  }

  listarGerentes(): Observable<GerenteDepartamento[]> {
    return this.http.get<GerenteDepartamento[]>(`${this.apiURL}/gerentes`);
  }

  adicionarGerente(usuarioId: number, departamento: string): Observable<GerenteDepartamento> {
    return this.http.post<GerenteDepartamento>(`${this.apiURL}/gerentes`, {
      usuarioId,
      departamento
    });
  }

  removerGerente(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiURL}/gerentes/${id}`);
  }

  classificarDepartamento(departamento: string, tipoUnidade: 'UA' | 'UG'): Observable<void> {
    return this.http.post<void>(`${this.apiURL}/departamentos/classificar`, {
      departamento,
      tipoUnidade
    });
  }

  listarResponsaveis(): Observable<UsuarioResponsavel[]> {
    return this.http.get<UsuarioResponsavel[]>(`${this.apiURL}/responsaveis`);
  }

  adicionarResponsavel(usuarioId: number, nomeResponsavel: string): Observable<UsuarioResponsavel> {
    return this.http.post<UsuarioResponsavel>(`${this.apiURL}/responsaveis`, {
      usuarioId,
      nomeResponsavel
    });
  }

  removerResponsavel(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiURL}/responsaveis/${id}`);
  }

  listarPendentes(): Observable<ResponsavelPendente[]> {
    return this.http.get<ResponsavelPendente[]>(`${this.apiURL}/responsaveis/pendentes`);
  }

  aprovarPendente(usuarioId: number): Observable<UsuarioResponsavel> {
    return this.http.post<UsuarioResponsavel>(`${this.apiURL}/responsaveis/pendentes/${usuarioId}/aprovar`, {});
  }

  recusarPendente(usuarioId: number): Observable<void> {
    return this.http.delete<void>(`${this.apiURL}/responsaveis/pendentes/${usuarioId}`);
  }

  buscarResponsaveisPat(busca: string): Observable<string[]> {
    return this.http.get<string[]>(`${this.apiURL}/responsaveis-pat`, { params: { busca } });
  }

  buscarConfiguracoesNotificacao(): Observable<ConfiguracaoNotificacao> {
    return this.http.get<ConfiguracaoNotificacao>(`${this.apiURL}/configuracoes-notificacao`);
  }

  salvarConfiguracoesNotificacao(limiteBaixoPct: number, limiteBomPct: number): Observable<ConfiguracaoNotificacao> {
    return this.http.put<ConfiguracaoNotificacao>(`${this.apiURL}/configuracoes-notificacao`, {
      limiteBaixoPct,
      limiteBomPct
    });
  }

  listarConfiguracoesUft(): Observable<ConfiguracaoUft[]> {
    return this.http.get<ConfiguracaoUft[]>(`${this.apiURL}/integracao-uft`);
  }

  salvarConfiguracaoUft(tipoApi: string, request: ConfiguracaoUftRequest): Observable<void> {
    return this.http.put<void>(`${this.apiURL}/integracao-uft/${tipoApi}`, request);
  }

  testarConexaoUft(tipoApi: string, request: ConfiguracaoUftRequest): Observable<ResultadoTesteUft> {
    return this.http.post<ResultadoTesteUft>(`${this.apiURL}/integracao-uft/${tipoApi}/testar`, request);
  }

  // Testers do proIAp — endpoints em /api/uso-ia, não em /api/admin
  listarTesters(): Observable<TesterProiap[]> {
    return this.http.get<TesterProiap[]>('/api/uso-ia/testers');
  }

  adicionarTester(email: string): Observable<TesterAdicionadoResponse> {
    return this.http.post<TesterAdicionadoResponse>('/api/uso-ia/testers', { email });
  }

  removerTester(usuarioId: number): Observable<void> {
    return this.http.delete<void>(`/api/uso-ia/testers/${usuarioId}`);
  }

  // limite null reseta pro padrão global (US$ 1,00).
  definirLimiteTester(usuarioId: number, limite: number | null): Observable<void> {
    return this.http.post<void>(`/api/uso-ia/testers/${usuarioId}/limite`, { limite });
  }

  removerTesterPendente(email: string): Observable<void> {
    return this.http.delete<void>('/api/uso-ia/testers/pendentes', { params: { email } });
  }

  statusNotificacaoVersao(versao: string): Observable<{ enviado: boolean }> {
    return this.http.get<{ enviado: boolean }>('/api/uso-ia/testers/notificar-versao', { params: { versao } });
  }

  notificarVersaoTesters(versao: string): Observable<{ enviados: number; jaEnviado: boolean }> {
    return this.http.post<{ enviados: number; jaEnviado: boolean }>(
      '/api/uso-ia/testers/notificar-versao', null, { params: { versao } });
  }

  listarConvidados(): Observable<Convidado[]> {
    return this.http.get<Convidado[]>('/api/admin/convidados');
  }

  listarSolicitacoesConvidados(): Observable<SolicitacaoConvidado[]> {
    return this.http.get<SolicitacaoConvidado[]>('/api/admin/convidados/solicitacoes');
  }

  aprovarSolicitacaoConvidado(email: string, limite: number, dias: number): Observable<unknown> {
    return this.http.post('/api/admin/convidados/aprovar', { email, limite, dias });
  }

  adicionarConvidado(email: string): Observable<ConvidadoAdicionadoResponse> {
    return this.http.post<ConvidadoAdicionadoResponse>('/api/admin/convidados', { email });
  }

  removerConvidado(usuarioId: number): Observable<void> {
    return this.http.delete<void>(`/api/admin/convidados/${usuarioId}`);
  }

  removerConvidadoPendente(email: string): Observable<void> {
    return this.http.delete<void>('/api/admin/convidados/pendentes', { params: { email } });
  }
}
