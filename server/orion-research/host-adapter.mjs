import { maybeOrionResearch } from './route.mjs';

// Call only from the same origin that already serves the Android native API.
// Pass the host's actual mobileWho() and hasPrivateAnalytics() implementations.
export function makeOrionHandler({ mobileWho, hasPrivateAnalytics }) {
  if (typeof mobileWho !== 'function' || typeof hasPrivateAnalytics !== 'function') {
    throw new TypeError('ORION requires the existing Android owner gate');
  }
  return (req, env) => maybeOrionResearch(req, env, async (request, bindings) => {
    const who = await mobileWho(request, bindings);
    if (!who?.device_id) return 'unauthenticated';
    return await hasPrivateAnalytics(bindings, who.device_id) === true ? 'owner' : 'forbidden';
  });
}
