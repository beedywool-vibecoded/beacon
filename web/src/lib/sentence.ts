// The context step sentences need (names of automations, chores, web apps), from the store.
import { webAppById } from './appStore';
import { store } from './store';
import { stepSentence, type SentenceContext, type Step } from './steps';

export const sentenceContext: SentenceContext = {
    automationName: (id) => store.automations.find((a) => a.id === id)?.name,
    choreName: (id) => store.chores.find((c) => c.id === id)?.name,
    pwaName: (id) => webAppById(id)?.name,
};

export const sentence = (s: Step) => stepSentence(s, sentenceContext);
