"""Exercise a fresh, local HelpDesk instance on port 8081. This test creates records.

Start with the portfolio and postgres profiles and a local model. For the test operator set
HELPDESK_STAFF_USERNAME=privateadmin, HELPDESK_STAFF_EMAIL=privateadmin@example.org and
HELPDESK_STAFF_PASSWORD=privatepassword123. Do not reuse these credentials in a deployment.
"""

import json
import re
from http.cookiejar import CookieJar
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import HTTPCookieProcessor, ProxyHandler, Request, build_opener

BASE_URL = "http://127.0.0.1:8081"


class Session:
    """Keep each user's session cookie and CSRF token separate."""

    def __init__(self):
        self.client = build_opener(ProxyHandler({}), HTTPCookieProcessor(CookieJar()))
        self.csrf_token = None

    def submit_form(self, path, **fields):
        page = self.client.open(BASE_URL + "/login", timeout=20).read().decode()
        token = re.search(r'name="_csrf" value="([^"]+)"', page)[1]
        body = urlencode({**fields, "_csrf": token}).encode()
        return self.client.open(BASE_URL + path, body, timeout=20)

    def get(self, path):
        return json.load(self.client.open(BASE_URL + "/api/demo/" + path, timeout=20))

    def login(self, username, password):
        result = self.submit_form("/login", username=username, password=password)
        assert result.geturl() == BASE_URL + "/", "Sign-in failed"
        data = self.get("bootstrap")
        self.csrf_token = data["csrfToken"]
        return data

    def send(self, path, http_method="POST", **fields):
        request = Request(
            BASE_URL + "/api/demo/" + path,
            data=json.dumps(fields).encode(),
            headers={"Content-Type": "application/json", "X-CSRF-TOKEN": self.csrf_token},
            method=http_method,
        )
        with self.client.open(request, timeout=20) as response:
            body = response.read()
            return json.loads(body) if body else None


def ticket_ids(data):
    return [ticket["id"] for ticket in data["tickets"]]


def check_identity_and_grouping(customer, staff):
    first = customer.login("Asha Rao", "customer")
    second = Session().login("ASHA.RAO@example.com", "customer")
    assert len(first["tickets"]) == 3
    assert ticket_ids(first) == ticket_ids(second)
    assert len(staff.login("priya.nair@example.com", "admin")["tickets"]) == 6

    board = staff.get("investigations")
    assert board["groupingAvailable"]
    group = board["incidents"][0]
    assert group["customerCount"] == 2
    assert "retrieval" not in board and "mode" not in group["brief"]
    revision = group["revision"]
    staff.send("investigations/review", revision=revision, decision="ACCEPTED",
               finding="Check order confirmation")
    related_ids = [ticket["id"] for ticket in group["reports"]]
    staff.send("investigations/resolve", revision=revision, ticketIds=related_ids,
               message="Your order confirmation has been restored.")
    tickets = staff.get("bootstrap")["tickets"]
    resolved = {ticket["id"] for ticket in tickets if ticket["status"] == "RESOLVED"}
    assert set(related_ids).issubset(resolved)
    print("Identity, group review and resolution passed")


def check_assignment_and_payment(customer, staff):
    ticket = customer.send("tickets", title="Test request", description="Test keyboard problem")
    data = staff.get("bootstrap")
    assert ticket["id"] in ticket_ids(data)
    path = f"tickets/{ticket['id']}"
    agent = data["agents"][0]
    updated = staff.send(path + "/assign", http_method="PATCH", agentId=agent["id"])
    assert updated["assignee"] == agent["name"]
    staff.send(path + "/charge", reason="Shipping", amount=45)
    receipt = customer.send("payments", ticketId=ticket["id"], method="UPI", quotedPrice=45)
    assert receipt["paidAt"]
    print("Assignment and payment passed")


def check_private_access(staff):
    customer = Session()
    customer.submit_form("/signup", name="Test Customer", username="privatecustomer",
                         email="privatecustomer@example.org", password="testpassword123")
    customer.login("privatecustomer@example.org", "testpassword123")
    ticket = customer.send("tickets", title="Private support issue", description="Test private customer")
    assert ticket["id"] not in ticket_ids(staff.get("bootstrap"))
    try:
        staff.get(f"tickets/{ticket['id']}/comments")
    except HTTPError as error:
        assert error.code == 404, error.code
    else:
        raise AssertionError("Demo staff could read a private conversation")

    operator = Session().login("privateadmin", "privatepassword123")
    assert ticket_ids(operator) == [ticket["id"]]
    assert not operator["agents"]
    print("Private customer and staff isolation passed")


if __name__ == "__main__":
    customer, staff = Session(), Session()
    check_identity_and_grouping(customer, staff)
    check_assignment_and_payment(customer, staff)
    check_private_access(staff)
