
import matplotlib.pyplot as plt
import numpy as np

costs = []
iterations = 0
with open("C:\\Users\\Ginetik\\Work\\BAI\\PRC6\\out.txt") as file:
    logs = file.read().split(",")
    for i in logs:
        costs.append(float(i))
        iterations += 1
print(costs)
plt.plot( np.linspace(0, 1, iterations), costs, color="blue")
plt.show()