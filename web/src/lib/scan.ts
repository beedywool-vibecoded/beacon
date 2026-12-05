// One scan at a time: a page asks for a tag (`holdTag`), HoldTagDialog shows "Hold a tag…" while the
// native side waits, and the promise settles with the tag, or null (cancelled, or a failure already
// said in the snackbar). A write to a tag with a password asks for it (the same dialog) and tries again.
import { reactive } from 'vue';
import { toast } from '@beedywool/kit/lib/ui';
import { BeaconNfc, scanError, type ScanOp, type TagInfo } from './nfc';

export const scanState = reactive({
    open: false,
    title: '',
    hint: '',
    /** Asking for the tag's password: the answer, or null when cancelled */
    asking: null as null | ((password: string | null) => void),
    /** When this wait began: a close event left over from the previous wait's dialog must not cancel it */
    since: 0,
});

const HOLD = 'Hold a tag to the back of your phone.';

// The native side says why a tag didn't do: the wait goes on, the dialog's line changes
void BeaconNfc.addListener('scanNote', (e) => {
    if (scanState.open) scanState.hint = e.message;
}).catch(() => {});

function askPassword(): Promise<string | null> {
    return new Promise((resolve) => {
        scanState.asking = (p) => {
            scanState.asking = null;
            resolve(p);
        };
    });
}

const takesPassword = (op: ScanOp): op is Extract<ScanOp, { password?: string }> =>
    op.op === 'write' || op.op === 'writeRaw' || op.op === 'erase';

/** Waits for a tag and does `op` on it. Resolves with the tag, or null when it didn't happen. */
export async function holdTag(op: ScanOp, title: string, hint = HOLD): Promise<TagInfo | null> {
    scanState.title = title;
    scanState.hint = hint;
    scanState.since = Date.now();
    scanState.open = true;
    try {
        for (;;) {
            try {
                const { tag } = await BeaconNfc.scan(op);
                return tag;
            } catch (e) {
                const err = scanError(e);
                if (err.code === 'auth' && takesPassword(op)) {
                    if (op.password) toast(err.message, true);
                    const password = await askPassword();
                    if (password === null) return null;
                    op = { ...op, password };
                    scanState.hint = HOLD;
                    continue;
                }
                if (err.code !== 'cancelled') toast(err.message, true);
                return null;
            }
        }
    } finally {
        scanState.open = false;
    }
}

export function cancelScan() {
    void BeaconNfc.cancel();
}
