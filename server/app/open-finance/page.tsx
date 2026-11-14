import OpenFinanceConnect from '../../components/OpenFinanceConnect';

export default function OpenFinancePage() {
  return (
    <main className="finance-page">
      <header className="page-header"><span className="wordmark">Katto</span><span>Conexões</span></header>
      <div className="page-heading">
        <h1>Open Finance</h1>
        <p>Conecte uma instituição para autorizar o compartilhamento dos seus dados financeiros.</p>
      </div>
      <OpenFinanceConnect />
      <footer className="connection-note">
        <h2>Você acompanha cada etapa</h2>
        <p>A seleção da instituição, a autenticação e o consentimento acontecem no Pluggy Connect. Nesta versão, a autorização ainda não importa dados para o aplicativo Android.</p>
      </footer>
    </main>
  );
}
