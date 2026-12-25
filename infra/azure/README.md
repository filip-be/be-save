# Azure

[main.bicep](main.bicep) describes the storage. The workflow "Deploy infrastructure" deploys it from `main`.

- Set it up: [onboarding](../../docs/infra/onboarding.md)
- Check it without deploying: `az bicep build --file infra/azure/main.bicep --stdout`
