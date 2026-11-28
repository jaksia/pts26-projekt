# Assignment – Power Grid Game

Your task is to implement a component that handles the logic of the board game Power Grid. You can find the [rules](https://www.riograndegames.com/wp-content/uploads/2018/12/Power-Grid-Recharged-Rules.pdf) here.

## Design

I have prepared a [design](pts26.png) template for your implementation.

Note that the design is by no means complete. Most notably:

- You have to add appropriate constructors. Choose your constructors in a way that facilitates testing. For example, the card deck and building stacks do not need to be full.
- You have to add interfaces to separate classes that need to be decoupled.
- You will probably want to modify the `PowerPlantMarket` class to handle randomness more effectively.
- The design does not contain all the necessary attributes. 

It is also highly likely that I have overlooked something and that some issues still need to be resolved. Feel free to make any necessary changes and adjustments.

I recommend following the timeline below. However, note that you can work on individual parts of the project independently of the team effort.

- **11 November:** Form teams, understand the game rules, and familiarize yourselves with the design so that we can have a meaningful discussion during the lecture.
- **18 November:** Finish the common part of the project.
- **25 November:** Complete your individual work.

## Implementation Remarks

You should implement your project in either Python or Java. I have set up the projects for you, including several tools that might be helpful. See [pts26-python](https://github.com/relatko/pts26-python) and [pts26-java](https://github.com/relatko/pts26-java).

Note that if you use Python, your code must be type-annotated, and `mypy --strict` must report no errors. Do not use `Any` except when handling JSON.

This is a fairly large project, and implementing it entirely on your own would take too long. Therefore, you will collaborate with others on parts of the project.

- **Create teams** consisting of ideally three to five people, and fork the repository you agree to use. The green classes are provided in the project.

- **Collaboratively implement the white (trivial) and blue elements.** For the blue elements, create pull requests (typically one PR per element, although you may combine several very trivial elements into a single PR), discuss them, and merge them into the `main` branch. I recommend protecting the `main` branch by requiring at least one approval for every PR.

  Blue classes are not of particular interest to me. The number of points awarded for this part is quite limited (up to 20 points, including non-coding aspects of collaborative work such as creating and reviewing PRs). Therefore, do not overcomplicate things, but make the implementation sufficiently robust that you can write working integration tests. This also means that test coverage for these classes does not need to be extensive.

  As you collaborate, develop new features in separate branches and merge them into `main` via PRs after the code has been reviewed. Enable branch protection and try to keep the CI pipeline green. You can enforce this through branch protection rules.

  You may use GitHub Issues to track your progress and split large tasks into smaller ones. You may also want to meet once before starting work. If a class seems too large, you can either split its development into two PRs or divide the class into two smaller classes.

- **Implement the red classes individually.** After completing the collaborative part (or even before that, if you prefer), implement the red classes yourself, including their unit tests. This part of the project can be completed independently of the team effort.

  You should also prepare two integration tests. Ideally, you should first implement the relevant classes and finalize their constructors, but this is not strictly necessary.

  To reduce the workload, it is sufficient to implement one end-to-end scenario for each integration test. However, it should be clear that writing a complete set of integration tests would not be excessively tedious.

### Additional Constraints

- Unit tests for `AuctionPowerPlant` must be solitary.
- Unit tests for `Towns` must be sociable.

You may discuss technical aspects of the implementation with your teammates, but everyone must implement the red classes and the red integration tests independently. You can work on your local machine or use a private repository for your individual work.

You are free to use AI tools, but you are responsible for the results and are expected to understand the code you write.

You should use Git and maintain a reasonable commit history.

Note that you do not need the blue classes to work on the red classes. You are also free to modify the blue and green classes to suit the needs of your project. However, these changes should ideally be small enough that I can still easily identify the parts of the implementation that interest me.

## Instructions for Submitting Your Project

When you have formed a team, send me a list of the team members along with a link to your repository at [lukotka.pts@gmail.com](mailto:lukotka.pts@gmail.com).

Send your solution to [lukotka.pts@gmail.com](mailto:lukotka.pts@gmail.com). The deadline is **30 November 2026 at 23:59:59**. Late submissions will still be accepted, but the number of points awarded may be reduced.

Submit your solution in one of the following formats:

- A compressed folder containing the entire repository, including the hidden `.git` directory.
- A link to a private repository with read access granted to me (GitHub handle: `relatko`).

Also, include a link to the public repository used for the team part of the project, as well as links to the PRs you created and reviewed.
