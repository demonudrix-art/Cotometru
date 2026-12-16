import assert from 'node:assert/strict';
import {parseBwinSnapshot} from './bwin-adapter-v1.mjs';
const f={"id":"2:7921506","stage":"PreMatch","sport":{"id":4,"isEsport":false},"isVirtual":false,"isOpenForBetting":true,"startDate":"2026-12-16T19:30:00.000Z","participants":[{"id":40693699,"name":{"value":"Alan Browne"},"properties":{"type":"Player"}},{"id":40399004,"name":{"value":"Sunderland"},"properties":{"type":"AwayTeam"}},{"id":40399003,"name":{"value":"Crystal Palace"},"properties":{"type":"HomeTeam"}}],"optionMarkets":[{"id":208493939,"name":{"value":"Resultado del partido"},"status":"Visible","isMain":true,"version":261751997973,"sequenceNumber":1632,"parameters":[{"key":"Happening","value":"Goal"},{"key":"MarketType","value":"3way"},{"key":"Period","value":"RegularTime"}],"options":[{"id":812426075,"status":"Visible","name":{"value":"Sunderland AFC"},"price":{"odds":3.5},"parameters":{"optionTypes":["Max"],"fixtureParticipant":40399004}},{"id":812426074,"status":"Visible","name":{"value":"X"},"price":{"odds":3.5},"parameters":{"optionTypes":["Draw"]}},{"id":812426073,"status":"Visible","name":{"value":"Crystal Palace"},"price":{"odds":2.05},"parameters":{"optionTypes":["Max"],"fixtureParticipant":40399003}}]}]};
const at=1797409500000;
const r=parseBwinSnapshot({fixture:f},at);
assert.equal(r.length,1);assert.deepEqual([r[0].home,r[0].away,r[0].p1,r[0].px,r[0].p2],['Crystal Palace','Sunderland',2.05,3.5,3.5]);
assert.equal(parseBwinSnapshot({fixture:{...f,stage:'Live'}},at).length,0);
assert.equal(parseBwinSnapshot({fixture:f},Date.parse(f.startDate)).length,0);
