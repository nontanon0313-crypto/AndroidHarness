"""型ヒント挿入演習用: 図形の面積計算。"""


class Shape:
    def area(self):
        raise NotImplementedError("サブクラスで area() を実装してください")

    def describe(self):
        return "Shape with area " + str(self.area())


class Rectangle(Shape):
    def __init__(self, width, height):
        self.width = width
        self.height = height

    def area(self):
        return self.width * self.height


class Circle(Shape):
    def __init__(self, radius):
        self.radius = radius

    def area(self):
        return 3.14159 * self.radius * self.radius


class Triangle(Shape):
    def __init__(self, base, height):
        self.base = base
        self.height = height

    def area(self):
        return self.base * self.height / 2
