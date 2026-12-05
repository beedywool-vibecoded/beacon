<script setup lang="ts">
// Settings: the kit's page (General, the app's tabs, Account, Admin for admins), the tab in the
// address (/settings/storage). What the kit cards show comes from main.ts (`lock`, `settings`);
// the template's own tab is Storage, its connections (Drive, Telegram, Nextcloud). A new app adds
// its tabs to TABS and its cards to the `general`, `account` or `admin` slots.
import Icon from '@beedywool/kit/components/Icon.vue';
import SettingsPage from '@beedywool/kit/components/SettingsPage.vue';
import StorageCard from '@beedywool/kit/components/StorageCard.vue';
import type { SettingsTab } from '@beedywool/kit';

const TABS: SettingsTab[] = [{ id: 'storage', label: 'Storage', icon: 'storage' }];
</script>

<template>
    <SettingsPage :tabs="TABS">
        <template #tab-storage>
            <div class="cols">
                <div class="col">
                    <section class="card">
                        <div class="card-head">
                            <Icon name="storage" />
                            <h2>Connections</h2>
                        </div>
                        <StorageCard />
                    </section>
                </div>
                <div class="col" />
            </div>
        </template>
    </SettingsPage>
</template>

<style scoped>
.cols {
    display: flex;
    gap: 16px;
    align-items: flex-start;
}
.col {
    flex: 1 1 0;
    min-width: 0;
}
@media (max-width: 900px) {
    .cols {
        flex-direction: column;
        align-items: stretch;
    }
    .col:empty {
        display: none;
    }
}
</style>
