// The records being prepared on the Write page; kept while Beacon runs, so leaving the page and
// coming back (or "Edit and write" from a tag) finds them as they were.
import { reactive } from 'vue';
import type { RecordSpec } from './records';

export const draft = reactive({ records: [] as RecordSpec[] });
