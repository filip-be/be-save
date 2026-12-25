// The storage that all phones share. Deployed by .github/workflows/deploy-infra.yml.

param location string = resourceGroup().location

resource storage 'Microsoft.Storage/storageAccounts@2026-09-01' = {
  name: 'besave${uniqueString(resourceGroup().id)}'
  location: location
  kind: 'StorageV2'
  sku: { name: 'Standard_LRS' }
  properties: {
    allowBlobPublicAccess: false
    allowSharedKeyAccess: false
    minimumTlsVersion: 'TLS1_2'
    supportsHttpsTrafficOnly: true
  }

  resource blobs 'blobServices' = {
    name: 'default'
    properties: {
      isVersioningEnabled: true
      deleteRetentionPolicy: { enabled: true, days: 30 }
      containerDeleteRetentionPolicy: { enabled: true, days: 30 }
    }

    resource ledger 'containers' = {
      name: 'ledger'
    }
  }

  resource cleanup 'managementPolicies' = {
    name: 'default'
    dependsOn: [blobs]
    properties: {
      policy: {
        rules: [
          {
            name: 'delete-old-versions'
            type: 'Lifecycle'
            definition: {
              filters: { blobTypes: ['blockBlob'] }
              actions: {
                version: { delete: { daysAfterCreationGreaterThan: 365 } }
              }
            }
          }
        ]
      }
    }
  }
}

@description('Goes into the repository variable LEDGER_URL.')
output ledgerUrl string = '${storage.properties.primaryEndpoints.blob}${storage::blobs::ledger.name}'
