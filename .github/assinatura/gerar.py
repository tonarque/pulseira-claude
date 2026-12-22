"""Recria a chave de assinatura do APK a partir do segredo ASSINATURA.

O mesmo segredo gera sempre a mesma chave e o mesmo certificado, byte a byte. Assim o Android
aceita atualizar o app por cima, e o unico backup necessario e o segredo no gerenciador de senhas.
Mudar qualquer valor deste arquivo muda a assinatura e obriga todos a reinstalar.
"""
import datetime
import os
import sys

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.kdf.scrypt import Scrypt
from cryptography.hazmat.primitives.serialization import pkcs12
from cryptography.x509.oid import NameOID

ORDEM_P256 = 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551


def certificado(segredo: str):
    if len(segredo) < 32:
        sys.exit("O segredo ASSINATURA precisa ter pelo menos 32 caracteres aleatorios.")
    # 48 bytes para o resto da divisao nao favorecer nenhum valor.
    semente = Scrypt(salt=b"pulseira-claude/assinatura/v1", length=48, n=2**17, r=8, p=1).derive(segredo.encode())
    chave = ec.derive_private_key(int.from_bytes(semente, "big") % (ORDEM_P256 - 1) + 1, ec.SECP256R1())
    nome = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "Pulseira Claude")])
    utc = datetime.timezone.utc
    cert = (
        x509.CertificateBuilder()
        .subject_name(nome)
        .issuer_name(nome)
        .public_key(chave.public_key())
        .serial_number(1)
        .not_valid_before(datetime.datetime(2026, 1, 1, tzinfo=utc))
        .not_valid_after(datetime.datetime(2076, 1, 1, tzinfo=utc))
        .sign(chave, hashes.SHA256(), ecdsa_deterministic=True)
    )
    return chave, cert


if __name__ == "__main__":
    destino = sys.argv[1]
    chave, cert = certificado(os.environ["ASSINATURA"].strip())
    cofre = pkcs12.serialize_key_and_certificates(
        b"app", chave, cert, None, serialization.BestAvailableEncryption(os.environ["SENHA_COFRE"].encode())
    )
    with open(os.open(destino, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "wb") as f:
        f.write(cofre)
    print("Certificado SHA-256:", cert.fingerprint(hashes.SHA256()).hex())
