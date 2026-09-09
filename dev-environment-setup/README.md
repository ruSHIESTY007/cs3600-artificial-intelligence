# Development Environment Setup

> For any issues (troubleshooting) or inaccuracies, feel free to reach out to me at [sgadde31@gatech.edu](mailto:sgadde31@gatech.edu), or make a post on Ed Discussion. Your feedback will ensure that other students will have a seamless setup process!

## Table of Contents

## Overview and Troubleshooting
Assignments this semester will be provided using [Jupyter Notebooks](https://jupyter.org). When an assignment is released, you will receive an Jupyter Notebook file (an `.ipynb` file, formerly known as IPython Notebook). 

There are several ways for you to go about editing these notebooks to work on the assignments. This document will go over a few popular options, and how to get those setup.

> 📢 ~~Foreshadowing~~: Of the below options, Google Colab will require the least setup. However, learning to use `conda` is an incredibly valuable skill that could benefit you when working on personal projects or in the workplace! In my opinion, setting up `conda` and working in Visual Studio Code is the way to go (it’s what I personally use). 

> Please note that this guide assumes that you have Python installed on your machine (the environment we will provide will use Python 3.10). If you have not already installed [Python 3](https://www.python.org/downloads/), please do so.

You may run into issues throughout the setup process — this guide may overlook a niche detail here and there, and was created using MacOS (that said, the commands and steps *should* apply to Windows and Linux). 

If you run into issues anywhere in the setup process, first and foremost, try and debug it yourself! Learning to read output errors in the command line and act off of them is a very useful skill to have as a developer. Searching up common error outputs (Stack Overflow, Google) and reading documentation (on Conda, Colab, IDEs) can be very helpful in the debugging process. 

If you’re unable to resolve setup issues yourself, make a post on Ed, or come to Office Hours! The TAs would be more than happy to help walk you through any setup issues you’re facing so that you can work through the assignments.

## [Google Colab](https://colab.google)

Colab is a hosted Jupyter Notebook service that requires no setup to use and provides free access to computing resources, including GPUs and TPUs. Colab is especially well suited to machine learning, data science, and education.

Using Google Colab will require the least setup for you, as it will simply require you to upload the assignment files, and they will be ready for execution. You can upload the provided assignment files to Google Colab. You can also connect Google Colab with Google Drive or GitHub for a better file storage experience. 

> **Note:** Google Colab has a Gemini integration in the user interface. If you choose to use Google Colab for assignments, please remember the LLM Policy outlined in the course syllabus.

## [Conda](https://docs.conda.io/en/latest/)

Conda is a powerful package management and environment management system that is cross-platform and language-agnostic. It is commonly used for managing environments and dependencies when developing in Python, but it can handle packages from any language. Conda helps ensure that all necessary libraries and dependencies are isolated in a virtual environment, preventing conflicts between different projects.

In order to use the below options (IDE, Jupyter Notebook server), you’ll need to set up a virtual environment. To make things easier, we’ll provide you with an `environment.yml` file, a configuration file that will generate a `conda` virtual environment with all the packages needed to successfully run the assignments. 

### Installing Conda

In order to install `conda` on your machine, check out the following documentation: https://docs.anaconda.com/miniconda/miniconda-install/. This page will give you instructions to install `conda` on Windows, MacOS, or Linux. You can also find useful information about the ins and outs of `conda` in the page’s documentation. 

Alternatively, if you have Homebrew installed on your machine, you can also install `conda` using the following instructions in the command line: https://formulae.brew.sh/cask/miniconda.

```bash
brew install --cask miniconda
```
Once you’ve installed `conda`, you’ll need to [initialize it for shell interaction](https://docs.conda.io/projects/conda/en/latest/commands/init.html). To do this, run the following command in your terminal:

```bash
conda init
```

You may also need to source your `zshrc`, `bash_profile`, or `bashrc` file (this depends on what you use). You’ll need to execute one of the following commands: 

```bash
# if using zsh
source ~/.zshrc

# if using bash, it'll be one of the following
source ~/.bash_profile
source ~/.bashrc
```

Once you’ve initialized `conda` for shell interaction, you’ll need to exit and restart your terminal to ensure that the changes apply. 

## How to Use Conda (Basics)

Once you’ve successfully installed `conda`, you can create and manage isolated environments for your projects. For the purposes of this course, you’ll just need to create an environment once, which you can activate and deactivate when working on the 4 assignments. This repository has a `.yml` file for you to create an environment with, which can be found [here](./CS-3600-environment.yml) - **download the file**. Conda environments are activated and deactivated through the command line, so you’ll need to open a Command Prompt / Terminal. 

### Basic Conda Commands

- **Creating an Environment from a `.yml` File**:
    
    ```bash
    conda env create -f environment.yml
    ```
    
    This command reads the provided `environment.yml` file and creates a new `conda` environment with the specified packages and dependencies. For this course, the name of this environment will be `CS-3600`. 
    
    > ℹ️ Make sure you’re in the right directory where you’ve downloaded the `environment.yml` file when executing this command.
    
- **Activating an Environment**: This command activates the specified `conda` environment, making its packages available for use.
    
    ```bash
    conda activate <environment_name>
    
    # for this course, you'd execute the below command
    conda activate CS-3600
    ```
    
- **Deactivating an Environment**: This command deactivates the currently active `conda` environment, returning to the base environment.
    
    ```bash
    conda deactivate
    ```
    
- **Deleting an Environment**: This command removes the specified conda environment and all its packages.
    
    ```bash
    conda env remove -n <environment_name>
    
    # if you need to delete the CS-3600 environment, execute the below command
    conda env remove -n CS-3600 
    ```
These commands allow you to efficiently manage your development environments, ensuring that each project has access to the correct dependencies without interference from other projects.

## [Jupyter Notebook Server](https://jupyter.org/install)

You can spin up a Jupyter notebook server locally to work on your assignments! This option will require you to set up a virtual environment (see the section about `conda`) to execute cells in the notebooks. 

Once you’ve set up `conda` on your machine and installed the environment for the course, you’ll need to ensure that it’s visible for usage with your assignment files. 

First, if you haven’t already, activate your `conda` environment in the command line.

```bash
conda activate CS-3600
```

The environment has installed packages to allow you to set up and start a local Jupyter server to work on your assignments. Before you start your Jupyter server, however, you need to ensure that the virtual environment can be used in the notebooks. To do this, execute the following command: 

```bash
  python -m ipykernel install --user --name <name> --display-name "<display-name>"
  
  # for this course, you'd execute the specific command:
  python -m ipykernel install --user --name CS-3600 --display-name "CS-3600"
```

Now, your `conda` environment should be visible for use when selecting a kernel to execute cells in Jupyter notebooks. Let’s get the local Jupyter server started now. To do so, execute the following command:

```bash
jupyter notebook
```

The command prompt will then spit out a large output, but will provide a `localhost` link that you can navigate to (your Jupyter server is running locally at some random port). If successful, it’ll look something like this:

![Jupyter Notebook Server Preview](images/jupyter-server-preview.png)

This is effectively a file explorer. Now, you can navigate to the location of your assignment files and open them! Once opened, you should be able to select a Kernel in the preferences bar, like below:

![Select Kernel in Jupyter Server](images/select-kernel.png)

Once you’ve selected the kernel, you’ll be set for working on the assignments! Each time a new assignment is released, all you’ll have to do is select the CS-3600 environment as the kernel for execution after opening the Jupyter Notebook.

## [Visual Studio Code](https://code.visualstudio.com) / [PyCharm](https://www.jetbrains.com/pycharm/) (IDEs)

Integrated Development Environments, or IDEs, have become increasingly popular nowadays. Visual Studio Code and PyCharm are powerful editors that both have support for Jupyter Notebooks. After you’ve successfully created a `conda` environment for this course, you can easily add it as the interpreter for executing cells in the Jupyter Notebooks for your assignments. 

> **Note:** Visual Studio Code and PyCharm both have GitHub Copilot integrations and code completions in the user interface. If you choose to use either of these IDEs, please remember the LLM Policy outlined in the course syllabus.

### Visual Studio Code

> This is my go-to! ~ Sanskriti

Once you’ve opened the Jupyter Notebook file in Visual Studio Code (either the parent folder where the file is located, or the file itself), you’ll see options for you to select a kernel in the bottom-right.

![Visual Studio Code Preview](images/vscode-preview.png)

Select your created `conda` environment (`CS-3600`) from your Python Environments, and you should be all set to get working on your assignment! You may need to select this environment when working on later assignments as well.

### PyCharm

> **Note:** If you didn’t know already, you can get PyCharm Professional Edition for free as a part of the JetBrains Educational Licenses (this license applies for other products in the JetBrains suite as well). If you don’t find this necessary, the Community Edition also works great, and will meet all your needs for this course.

Once you’ve opened the Jupyter Notebook file in PyCharm (either the parent folder where the file is located, or the file itself), you’ll see options for you to select a kernel in the bottom-right. You may already have an interpreter selected, but we want to make sure that we use the one with all the packages installed.

![PyCharm Preview](images/pycharm-preview.png)

Once you click on this, the below pop-up should appear (yours might not look exactly like this). Click on “Add New Interpreter”, and then “Add Local Interpreter” in the next pop-up that appears:

<div style="display: flex; justify-content: space-between;">
    <div>
        <img src="images/pycharm-add-local-interpreter.png" alt="Add New Interpreter in PyCharm" />
    </div>
    <div>
        <img src="images/pycharm-select-interpreter.png" alt="Select Local Interpreter in PyCharm" />
    </div>
</div>

In the left menu, select “Conda Environment”. From the list of existing environments, select the one titled “CS-3600”, like the in the screenshot below. Once you’ve selected the right environment, click “OK”.

![PyCharm Add Python Interpreter](images/pycharm-add-python-interpreter.png)

From here, you should be set to start working on your assignments! You may need to select this environment as your kernel when working on later assignments as well.
