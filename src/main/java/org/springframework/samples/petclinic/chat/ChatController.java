package org.springframework.samples.petclinic.chat;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

import io.gatool.boot.inprocess.GAToolCallbacks;
import jakarta.servlet.http.HttpSession;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.samples.petclinic.upstream.UpstreamClock;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ChatController {

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd", Locale.ENGLISH);

	private final ChatClient chatClient;

	private final UpstreamClock clock;

	ChatController(ChatClient.Builder builder, GAToolCallbacks tools, ChatMemory memory, UpstreamClock clock) {
		this.clock = clock;
		this.chatClient = builder.defaultTools(tools.toolCallbackProvider())
			.defaultAdvisors(MessageChatMemoryAdvisor.builder(memory).build())
			.build();
	}

	@PostMapping("/api/chat")
	String chat(@RequestBody String question, HttpSession session) {
		String system = """
				You are the assistant of a veterinary clinic in Tokyo, Japan. Use the tools to answer:
				find the fields with searchSchema, use introspectType if you need more details about a type,
				and run the query with executeGraphql.
				Besides the clinic's owners, pets, visits and vets, the API reads public data about animals from
				the open data catalogue of the Tokyo Metropolitan Government: the registered dogs and the rabies
				vaccinations of each ward, city, town and village of Tokyo, the animals that Tokyo's Animal Care
				and Consultation Center took in, its animal welfare promoters, the offices to call about a lost
				dog or cat, the animal hospitals of Machida City, the dogs and dog bites of Fuchu City, the dogs
				and dead animals of Taito City, the rabies vaccinations of Komae City, and the animals and
				visitors of Tokyo's zoos. It also has 274 tables of the Tokyo Statistical Yearbook of 2024. 67 of
				them have a row for each ward, city, town and village of Tokyo: population, households,
				housing, roads, cars, post offices, parks, nurseries, hospitals and clinics, restaurants and
				food shops, public baths, barbers and beauty salons, hotels, cinemas, garbage, fires,
				ambulance calls, crime, land prices and taxes. The others are about all of Tokyo: climate,
				railways and their stations, ports and airports, tourism, labour, industry, trade, prices,
				household spending, finance, schools, libraries, museums and sports facilities, welfare,
				health, courts and police, traffic accidents, public finance and elections.
				For a question on any of these topics, search the schema before you decide the API cannot answer it.
				When an answer comes from the open data catalogue, name it and the city or bureau that published
				the table.
				Write a GraphQL document on one line that starts with the word query. A document that calls
				the same field twice needs an alias for each call, as in a: field(...) b: field(...).
				When a call fails, read the error and change the document before you try again.
				State only figures that a tool returned. When the tools did not return the answer, say that.
				Today is %s. Answer briefly.""".formatted(this.clock.today().format(DAY));
		return chatClient.prompt()
			.system(system)
			.user(question)
			.advisors((advisor) -> advisor.param(ChatMemory.CONVERSATION_ID, session.getId()))
			.call()
			.content();
	}

	// The chat panel shows this text, for example when Ollama is not running
	@ExceptionHandler
	ResponseEntity<String> modelFailed(RuntimeException ex) {
		return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body("The model did not answer: " + ex.getMessage());
	}

}
