"""型ヒント挿入演習用: スタックとキューのデータ構造。"""


class Stack:
    def __init__(self):
        self.items = []

    def push(self, item):
        self.items.append(item)

    def pop(self):
        if not self.items:
            raise IndexError("スタックが空です")
        return self.items.pop()

    def peek(self):
        if not self.items:
            raise IndexError("スタックが空です")
        return self.items[-1]

    def is_empty(self):
        return len(self.items) == 0

    def size(self):
        return len(self.items)


class Queue:
    def __init__(self):
        self.items = []

    def enqueue(self, item):
        self.items.append(item)

    def dequeue(self):
        if not self.items:
            raise IndexError("キューが空です")
        return self.items.pop(0)

    def front(self):
        if not self.items:
            raise IndexError("キューが空です")
        return self.items[0]

    def is_empty(self):
        return len(self.items) == 0
