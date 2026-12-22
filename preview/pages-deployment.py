"""Track verified Pages deployments and restore one after a failed check."""

import json
import os
import sys
import time
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen
from uuid import UUID


DEPLOYMENT_TASK = "katto-preview-verified"


def request_json(url, token, data=None):
    headers = {"Authorization": f"Bearer {token}", "Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    body = None if data is None else json.dumps(data).encode()
    try:
        with urlopen(Request(url, data=body, headers=headers), timeout=20) as response:
            return json.load(response)
    except HTTPError as error:
        raise RuntimeError(f"API {url}: HTTP {error.code}") from None


def pages(path="", data=None):
    account, project = os.environ["CLOUDFLARE_ACCOUNT_ID"], os.environ["PAGES_PROJECT"]
    base = f"https://api.cloudflare.com/client/v4/accounts/{account}/pages/projects/{project}"
    response = request_json(base + path, os.environ["CLOUDFLARE_API_TOKEN"], data)
    if not response.get("success"):
        raise RuntimeError("A API do Cloudflare Pages retornou uma falha.")
    return response["result"]


def github(path="", data=None):
    base = f"{os.environ['GITHUB_API_URL']}/repos/{os.environ['GITHUB_REPOSITORY']}/deployments"
    return request_json(base + path, os.environ["GH_TOKEN"], data)


def verified_target():
    query = urlencode({"task": DEPLOYMENT_TASK, "environment": os.environ["PAGES_PROJECT"], "per_page": 1})
    records = github(f"?{query}")
    if not records:
        return os.environ["INITIAL_VERIFIED_DEPLOYMENT"]
    payload = records[0]["payload"]
    if isinstance(payload, str):
        payload = json.loads(payload)
    return payload["pages_deployment_id"]


def get_target(deployment_id):
    deployment_id = str(UUID(deployment_id))
    target = pages(f"/deployments/{deployment_id}")
    expected_url = f"https://{deployment_id[:8]}.{os.environ['PAGES_PROJECT']}.pages.dev"
    if (target["id"] != deployment_id or target["url"] != expected_url
            or target["environment"] != "production" or target["latest_stage"]["status"] != "success"):
        raise RuntimeError("O último deploy validado não está disponível para rollback.")
    return target


def prepare():
    target = get_target(verified_target())
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        print(f"id={target['id']}", file=output)
    print(f"Deploy validado para recuperação: {target['id']}")


def owned_by_run(deployment):
    metadata = ((deployment or {}).get("deployment_trigger") or {}).get("metadata") or {}
    return (metadata.get("commit_hash") == os.environ["GITHUB_SHA"]
            and metadata.get("commit_message") == os.environ["PAGES_RUN_LABEL"])


def record():
    active = pages()["canonical_deployment"]
    if not owned_by_run(active) or active["latest_stage"]["status"] != "success":
        raise RuntimeError("O deploy ativo não corresponde à execução verificada.")
    deployment = github(data={
        "ref": os.environ["GITHUB_SHA"],
        "task": DEPLOYMENT_TASK,
        "environment": os.environ["PAGES_PROJECT"],
        "description": "Prévia publicada e verificada no Cloudflare Pages",
        "auto_merge": False,
        "required_contexts": [],
        "production_environment": True,
        "payload": {"pages_deployment_id": active["id"]},
    })
    github(f"/{deployment['id']}/statuses", {
        "state": "success",
        "environment_url": os.environ["PAGES_PUBLIC_URL"],
        "log_url": f"{os.environ['GITHUB_SERVER_URL']}/{os.environ['GITHUB_REPOSITORY']}/actions/runs/{os.environ['GITHUB_RUN_ID']}",
    })
    print(f"Deploy validado registrado: {active['id']}")


def restore():
    target = get_target(os.environ["ROLLBACK_DEPLOYMENT"])
    ambiguous_publish = os.environ["PUBLISH_OUTCOME"] == "failure"
    for attempt in range(6):
        project = pages()
        active = project["canonical_deployment"]
        if owned_by_run(active) and active["id"] != target["id"]:
            break
        if active["id"] != target["id"]:
            raise RuntimeError("Outro deploy está ativo. Rollback interrompido para preservá-lo.")
        if not ambiguous_publish:
            print("O deploy validado já está ativo.")
            break
        latest = project.get("latest_deployment")
        stage = ((latest or {}).get("latest_stage") or {}).get("status")
        if owned_by_run(latest) and stage in {"failure", "canceled"}:
            print("A publicação falhou antes de ficar ativa. O deploy anterior foi preservado.")
            return
        if attempt < 5:
            time.sleep(5)
    else:
        raise RuntimeError("A publicação não pôde ser confirmada. O deploy anterior ainda está ativo; confira o estado no Cloudflare Pages.")

    if active["id"] != target["id"]:
        pages(f"/deployments/{target['id']}/rollback", {})

    for attempt in range(6):
        if pages()["canonical_deployment"]["id"] == target["id"]:
            with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
                print(f"url={target['url']}", file=output)
                print("restored=true", file=output)
            print(f"Deploy validado restaurado: {target['id']}")
            return
        if attempt < 5:
            time.sleep(5)
    raise RuntimeError("O Cloudflare Pages não confirmou a restauração do deploy validado.")


if __name__ == "__main__":
    try:
        {"prepare": prepare, "record": record, "restore": restore}[sys.argv[1]]()
    except (KeyError, RuntimeError, ValueError) as error:
        sys.exit(str(error))
