"""Email the outcome of a rollback via Gmail SMTP over TLS."""

import os
import smtplib
import ssl
import sys
from email.message import EmailMessage


def send_notification():
    address = os.environ.get("ROLLBACK_EMAIL_ADDRESS", "").strip()
    password = "".join(os.environ.get("ROLLBACK_EMAIL_APP_PASSWORD", "").split())
    if not address or not password:
        sys.exit("Configure ROLLBACK_EMAIL_ADDRESS e ROLLBACK_EMAIL_APP_PASSWORD nos secrets do Actions.")

    message = EmailMessage()
    message["Subject"] = "Katto | Rollback da prévia acionado"
    message["From"] = address
    message["To"] = address
    message.set_content(
        f"{os.environ['ROLLBACK_RESULT']}\n\n"
        f"Deploy de destino: {os.environ['ROLLBACK_DEPLOYMENT']}\n"
        f"Execução no GitHub Actions: {os.environ['ACTIONS_RUN_URL']}\n"
    )

    try:
        with smtplib.SMTP_SSL("smtp.gmail.com", 465, timeout=20, context=ssl.create_default_context()) as smtp:
            smtp.login(address, password)
            smtp.send_message(message)
    except smtplib.SMTPResponseException as error:
        sys.exit(f"Envio do alerta rejeitado pelo Gmail (SMTP {error.smtp_code}).")
    except (smtplib.SMTPException, OSError) as error:
        sys.exit(f"Falha no envio do alerta por SMTP ({type(error).__name__}).")

    print("Alerta de rollback aceito pelo servidor SMTP.")


if __name__ == "__main__":
    send_notification()
