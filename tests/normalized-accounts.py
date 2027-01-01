# Local integration smoke test only. Start a fresh PostgreSQL-backed instance on port 8081 with
# HELPDESK_STAFF_USERNAME=privateadmin, HELPDESK_STAFF_EMAIL=privateadmin@example.org and
# HELPDESK_STAFF_PASSWORD=privatepassword123. This script intentionally creates test data.
import json,re,time
from urllib.request import build_opener,ProxyHandler,HTTPCookieProcessor,Request
from urllib.parse import urlencode
from http.cookiejar import CookieJar
from urllib.error import HTTPError
base='http://localhost:8081'
def client():
 return build_opener(ProxyHandler({}),HTTPCookieProcessor(CookieJar()))
def call(c,path,data=None,headers={},method=None):
 return c.open(Request(base+path,data,headers,method=method),timeout=20)
def auth(c,path,**args):
 html=call(c,'/login').read().decode()
 token=re.search(r'name="_csrf" value="([^"]+)"',html)[1]
 return call(c,path,urlencode(dict(**args,_csrf=token)).encode())
def login(c,name,pwd):
 r=auth(c,'/login',username=name,password=pwd);assert r.geturl().endswith('/'),r.geturl()
 return json.load(call(c,'/api/demo/bootstrap'))
def post(c,path,u,verb='POST',**data):
 return call(c,'/api/demo/'+path,json.dumps(data).encode(),{'Content-Type':'application/json','X-CSRF-TOKEN':u['csrfToken']},verb)
a,b,staff,agent,private,realadmin=[client() for _ in range(6)]
time.sleep(8)
asha=login(a,'Asha Rao','customer')
assert len(asha['tickets'])==3
asha2=login(b,'ASHA.RAO@example.com','customer');assert [t['id'] for t in asha['tickets']]==[t['id'] for t in asha2['tickets']]
u=login(staff,'priya.nair@example.com','admin')
assert len(u['tickets'])==6
board=json.load(call(staff,'/api/demo/investigations'));item=board['incidents'][0]
assert item['customerCount']==2
post(staff,'investigations/review',u,revision=item['revision'],decision='ACCEPTED',finding='Test shared cause')
post(staff,'investigations/resolve',u,revision=item['revision'],ticketIds=[t['id'] for t in item['reports']],message='Test resolved')
print('Cross-browser identity and semantic resolution passed',flush=True)
t=json.load(post(a,'tickets',asha,title='Test request',description='Test keyboard problem'))
u=json.load(call(staff,'/api/demo/bootstrap'))
assert t['id'] in [t['id'] for t in u['tickets']]
post(staff,'tickets/'+str(t['id'])+'/assign',u,'PATCH',agentId=u['agents'][0]['id'])
post(staff,'tickets/'+str(t['id'])+'/charge',u,reason='Shipping',amount=45)
receipt=json.load(post(a,'payments',asha,ticketId=t['id'],method='UPI',quotedPrice=45))
assert receipt['paidAt']
r=auth(private,'/signup',name='Test Customer',username='privatecustomer',email='privatecustomer@example.org',password='testpassword123')
p=login(private,'privatecustomer@example.org','testpassword123')
pt=json.load(post(private,'tickets',p,title='Private support issue',description='Test private customer'))
assert pt['id'] not in [t['id'] for t in json.load(call(staff,'/api/demo/bootstrap'))['tickets']]
try:call(staff,'/api/demo/tickets/'+str(pt['id'])+'/comments');raise AssertionError('private leak')
except HTTPError as e:assert e.code==404,e.code
ra=login(realadmin,'privateadmin','privatepassword123')
assert [t['id'] for t in ra['tickets']]==[pt['id']]
assert not ra['agents']
print('Private scope, payment, assignment and permission tests passed',flush=True)
