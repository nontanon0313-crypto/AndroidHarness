"""型ヒント挿入演習用: 簡単な金融計算。"""


class BankAccount:
    def __init__(self, owner, balance):
        self.owner = owner
        self.balance = balance

    def deposit(self, amount):
        self.balance += amount

    def withdraw(self, amount):
        if amount > self.balance:
            raise ValueError("残高不足です")
        self.balance -= amount

    def get_balance(self):
        return self.balance


class CreditCard:
    def __init__(self, card_number, limit):
        self.card_number = card_number
        self.limit = limit
        self.debt = 0

    def charge(self, amount):
        if self.debt + amount > self.limit:
            raise ValueError("限度額を超えています")
        self.debt += amount

    def pay(self, amount):
        self.debt -= amount
        if self.debt < 0:
            self.debt = 0

    def remaining(self):
        return self.limit - self.debt


class Loan:
    def __init__(self, principal, rate, months):
        self.principal = principal
        self.rate = rate
        self.months = months

    def monthly_payment(self):
        if self.rate == 0:
            return self.principal / self.months
        r = self.rate / 12 / 100
        factor = (1 + r) ** self.months
        return self.principal * r * factor / (factor - 1)
