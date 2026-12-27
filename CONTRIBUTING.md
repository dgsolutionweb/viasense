# Como contribuir

## Baixar e compilar

O projeto usa um submódulo, então clone com:

```bash
git clone --recurse-submodules https://github.com/dgsolutionweb/scanner-obd.git
```

Você precisa do JDK 21 e do Android SDK (compileSdk 37).

```bash
./gradlew :library:test :androbd:testDebugUnitTest
./gradlew :androbd:assembleDebug
```

## Antes de abrir um pull request

- Os testes precisam passar.
- Mudança de tela: inclua um print.
- Nunca suba chaves de assinatura, APKs, senhas ou dados pessoais.
- O código é GPL-3.0: ao contribuir, você concorda com essa licença.

Testar sem carro: no app, escolha o modo de demonstração.
