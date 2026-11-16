// Calendar UI uses real APIs and stored courses/quizzes/plans; no LLM is needed for event management.
import {createRequire} from 'node:module';
import assert from 'node:assert/strict';
const require=createRequire(import.meta.url);
const {chromium}=require('../frontend/target/browser-tools/node_modules/playwright-core');
const browser=await chromium.launch({executablePath:'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',headless:true});
const page=await browser.newPage();page.setDefaultTimeout(30_000);
const headers={Authorization:'Basic '+Buffer.from(process.env.STUDY_USERNAME+':'+process.env.STUDY_PASSWORD).toString('base64')};
const read=async()=> {
  for(let i=0;i<30;i++) {
    const response=await fetch('http://localhost:8091/api/calendar?from=2026-09-01T00:00:00Z&to=2026-12-31T00:00:00Z',{headers});
    if(response.status===409){await new Promise(r=>setTimeout(r,100));continue;}
    assert.equal(response.status,200);return response.json();
  }
  throw Error('Calendar remained busy.');
};
const mode=async value=>fetch('http://127.0.0.1:8092/mode',{method:'POST',body:JSON.stringify({mode:value})});
const idle=()=>page.waitForFunction(()=>!document.querySelector('#calendar-controls').inert);
const set=async(id,value)=>page.locator(id).evaluate((field,value)=>{field.value=value;field.dispatchEvent(new CustomEvent('change',{bubbles:true}));},value);
const date=async value=>{await set('#calendar-date',value);await idle();};
const eventDate=async value=>{await set('#calendar-event-start-date',value);await set('#calendar-event-end-date',value);};
const login=async()=>{
  await page.goto('http://localhost:8090');await page.locator('#username input').fill(process.env.STUDY_USERNAME);await page.locator('#password input').fill(process.env.STUDY_PASSWORD);
  await page.locator('#sign-in').click();await page.locator('#open-calendar').click();await page.locator('#calendar-grid').waitFor();await idle();
};
const saved=async()=>{await page.waitForFunction(()=>document.querySelector('#calendar-event-title input').value==='');await idle();};
try {
  await mode('unavailable');const before=(await(await fetch('http://127.0.0.1:8092/stats')).json()).calls;
  await login();let state=await read();assert.equal(state.events.filter(e=>e.sourceKind==='COURSE').length,4);
  assert.equal(state.events.filter(e=>e.sourceKind==='STUDY_PLAN').length,4);
  assert.equal(state.zoneId,'America/Toronto');await date('2026-12-10');
  await page.getByText('Add or schedule an event',{exact:true}).click();
  await page.locator('#calendar-event-course').click();await page.getByRole('option',{name:'CLI verification course',exact:true}).click();await idle();
  await eventDate('2026-12-10');await page.locator('#calendar-event-title input').fill('Assignment <review> & plan');await page.locator('#calendar-event-title input').press('Tab');
  await page.locator('#calendar-save-event').click();await saved();state=await read();assert.ok(state.events.some(e=>e.title==='Assignment <review> & plan'));
  const assignment=state.events.find(e=>e.title==='Assignment <review> & plan');
  await page.locator(`[data-event-id="${assignment.eventId}"]`).waitFor();assert.equal(await page.locator('#calendar h4 review').count(),0);
  await page.locator('#calendar-event-title input').fill('Conflicting event');await page.locator('#calendar-save-event').click();
  await page.locator('#calendar-error').filter({hasText:'overlaps'}).waitFor();await idle();assert.equal(await page.locator('#calendar-event-title input').inputValue(),'Conflicting event');
  await page.locator('#calendar-event-type').click();await page.getByRole('option',{name:'QUIZ',exact:true}).click();
  await page.waitForFunction(()=>document.querySelector('#calendar-progress').textContent==='');await idle();
  await page.locator('#calendar-event-quiz').click();await page.getByRole('option',{name:/4 questions/}).click();
  await eventDate('2026-12-11');await page.locator('#calendar-event-title input').fill('Scheduled practice quiz');await page.locator('#calendar-save-event').click();
  await saved();state=await read();assert.ok(state.events.some(e=>e.title==='Scheduled practice quiz'));
  const scheduled=state.events.find(e=>e.title==='Scheduled practice quiz');assert.equal(scheduled.sourceKind,'QUIZ');assert.ok(scheduled.quizId);
  await eventDate('2026-12-12');await page.locator('#calendar-event-title input').fill('Scheduled practice quiz');await page.locator('#calendar-save-event').click();
  await saved();state=await read();assert.ok(state.events.some(e=>e.eventId===scheduled.eventId&&e.startTime.startsWith('2026-12-12')));
  assert.equal(state.events.filter(e=>e.quizId===scheduled.quizId).length,1);
  await page.locator('#calendar-view').click();await page.getByRole('option',{name:'Week',exact:true}).click();await idle();
  await page.waitForFunction(()=>document.querySelectorAll('.calendar-day').length===7);
  assert.equal(await page.locator('.calendar-day').count(),7);
  await page.locator('#calendar-day-2026-12-10').click();await page.getByRole('heading',{name:'Events on 2026-12-10',exact:true}).waitFor();
  assert.equal(await page.locator('.calendar-event').count(),1);
  await page.getByRole('button',{name:'Show all events in period'}).click();
  await page.locator('#calendar-view').click();await page.getByRole('option',{name:'Agenda',exact:true}).click();await page.locator('#calendar-grid').waitFor({state:'detached'});await idle();assert.equal(await page.locator('#calendar-grid').count(),0);
  await page.locator('#calendar-course-filter').click();await page.getByRole('option',{name:'GUI verification course',exact:true}).click();await idle();
  await page.getByRole('heading',{name:'Assignment <review> & plan',exact:true}).waitFor({state:'detached'});
  assert.equal(await page.getByRole('heading',{name:'Assignment <review> & plan',exact:true}).count(),0);
  await page.locator('#calendar-course-filter').click();await page.getByRole('option',{name:'CLI verification course',exact:true}).click();await idle();
  await page.getByRole('heading',{name:'Assignment <review> & plan',exact:true}).waitFor();
  await page.getByRole('button',{name:'Remove event Assignment <review> & plan',exact:true}).click();await page.locator(`[data-event-id="${assignment.eventId}"]`).waitFor({state:'detached'});await idle();assert.ok(!(await read()).events.some(e=>e.eventId===assignment.eventId));
  await page.getByRole('button',{name:'Unschedule quiz Scheduled practice quiz',exact:true}).click();await page.locator(`[data-event-id="${scheduled.eventId}"]`).waitFor({state:'detached'});await idle();assert.ok(!(await read()).events.some(e=>e.quizId===scheduled.quizId));
  await page.locator('#calendar-event-title input').fill('Scheduled practice quiz');await page.locator('#calendar-save-event').click();await saved();assert.ok((await read()).events.some(e=>e.quizId===scheduled.quizId));
  await page.locator('#calendar-view').click();await page.getByRole('option',{name:'Month',exact:true}).click();await idle();
  await page.locator('#calendar-grid').waitFor();
  await page.locator('#calendar-next').click();await page.getByRole('heading',{name:'January 2027',exact:true}).waitFor();await idle();
  await page.locator('#calendar-previous').click();await page.getByRole('heading',{name:'December 2026',exact:true}).waitFor();await idle();
  await page.locator('#calendar-day-2027-01-01').click();await page.getByRole('heading',{name:'January 2027',exact:true}).waitFor();await idle();
  await page.locator('#calendar-previous').click();await page.getByRole('heading',{name:'December 2026',exact:true}).waitFor();await idle();
  await page.setViewportSize({width:390,height:844});assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
  await page.screenshot({path:'frontend/target/f10-calendar-mobile.png',fullPage:true});
  await page.reload();await login();await date('2026-12-10');await page.getByRole('heading',{name:'Scheduled practice quiz',exact:true}).waitFor();
  await page.setViewportSize({width:1280,height:900});await page.screenshot({path:'frontend/target/f10-calendar.png',fullPage:true});
  assert.equal((await(await fetch('http://127.0.0.1:8092/stats')).json()).calls,before);
  console.log('PASS: F10 dashboard month/week/agenda, navigation, course filters, course/study projections, assignment creation/removal, conflict preservation, linked quiz schedule/reschedule/unschedule, reload, mobile wrapping, and event management without AI.');
} catch(error){console.log(error.stack);await page.screenshot({path:'frontend/target/f10-failure.png',fullPage:true});process.exitCode=1;}
finally{await mode('valid');await browser.close();}
