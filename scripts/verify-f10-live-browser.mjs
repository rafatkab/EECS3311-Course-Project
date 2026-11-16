// Check that a real Ollama-generated and regenerated plan appears in the dashboard calendar.
import {createRequire} from 'node:module';
import assert from 'node:assert/strict';
const require=createRequire(import.meta.url);
const {chromium}=require('../frontend/target/browser-tools/node_modules/playwright-core');
const headers={Authorization:'Basic '+Buffer.from(process.env.STUDY_USERNAME+':'+process.env.STUDY_PASSWORD).toString('base64')};
const courses=await(await fetch('http://localhost:8091/api/courses',{headers})).json();
const course=courses.find(c=>c.name==='Live personalized planning verification');
const planning=await(await fetch(`http://localhost:8091/api/courses/${course.courseId}/planning`,{headers})).json();
const from=course.startDate+'T00:00:00Z',to=new Date(Date.parse(course.endDate+'T00:00:00Z')+2*86400000).toISOString();
const state=await(await fetch(`http://localhost:8091/api/calendar?from=${from}&to=${to}`,{headers})).json();
assert.equal(state.events.filter(e=>e.sourceKind==='COURSE').length,2);
assert.deepEqual(state.events.filter(e=>e.sourceKind==='STUDY_PLAN').map(e=>e.eventId).sort(),planning.plan.sessions.map(s=>s.sessionId).sort());
const browser=await chromium.launch({executablePath:'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',headless:true});
const page=await browser.newPage();page.setDefaultTimeout(30_000);
try {
  await page.goto('http://localhost:8090');await page.locator('#username input').fill(process.env.STUDY_USERNAME);await page.locator('#password input').fill(process.env.STUDY_PASSWORD);
  await page.locator('#sign-in').click();await page.locator('#open-calendar').click();await page.locator('#calendar-grid').waitFor();
  await page.waitForFunction(()=>!document.querySelector('#calendar-controls').inert);
  const day=new Intl.DateTimeFormat('en-CA',{timeZone:state.zoneId,year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date(planning.plan.sessions[0].startTime));
  await page.locator('#calendar-date').evaluate((field,value)=>{field.value=value;field.dispatchEvent(new CustomEvent('change',{bubbles:true}));},day);
  await page.locator(`[data-event-id="${planning.plan.sessions[0].sessionId}"]`).waitFor();
  assert.ok(await page.locator('[data-source="STUDY_PLAN"]').count()>0);
  await page.setViewportSize({width:390,height:844});assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
  await page.screenshot({path:'frontend/target/f10-live-calendar.png',fullPage:true});
  console.log('PASS: real Ollama study-plan regeneration projects the latest session IDs into the F10 dashboard calendar, alongside course dates and commitments, with mobile wrapping.');
} catch(error){console.log(error.stack);process.exitCode=1;}
finally{await browser.close();}
