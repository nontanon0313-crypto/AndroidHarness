"""型ヒント挿入演習用: データモデルの定義。"""


class User:
    def __init__(self, name, email):
        self.name = name
        self.email = email

    def get_name(self):
        return self.name

    def get_email(self):
        return self.email


class Product:
    def __init__(self, product_id, title, price):
        self.product_id = product_id
        self.title = title
        self.price = price

    def calculate_total(self, quantity):
        return self.price * quantity

    def is_expensive(self, threshold):
        return self.price > threshold


class Order:
    def __init__(self, order_id, user):
        self.order_id = order_id
        self.user = user
        self.items = []

    def add_item(self, product, quantity):
        self.items.append((product, quantity))

    def get_total(self):
        total = 0
        for product, quantity in self.items:
            total += product.calculate_total(quantity)
        return total
